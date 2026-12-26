package com.salesmanager.shop.admin.controller.orders;

import com.salesmanager.core.business.repositories.order.OrderRepository;
import com.salesmanager.core.business.services.order.CheckoutVrblDraft;
import com.salesmanager.core.business.services.tax.InvoiceRestCall;
import com.salesmanager.core.business.services.tax.SandboxInvoiceReference;
import com.salesmanager.core.business.services.tax.VertexEInvoiceDocuments;
import com.salesmanager.core.business.services.tax.VertexFranceSandbox;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.order.Order;
import com.salesmanager.core.model.order.PurchaseInvoiceReview;
import com.salesmanager.core.model.order.orderstatus.OrderStatus;
import com.salesmanager.shop.constants.Constants;
import jakarta.persistence.EntityManager;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/admin/orders/{orderId}/ap-review")
@PreAuthorize("hasRole('ORDER')")
public class PurchaseInvoiceReviewController {
    private static final String DRAFT = "Saved checkout draft";
    private final OrderRepository orders;
    private final EntityManager db;
    private final VertexFranceSandbox archive;

    public PurchaseInvoiceReviewController(OrderRepository orders, EntityManager db, VertexFranceSandbox archive) {
        this.orders = orders;
        this.db = db;
        this.archive = archive;
    }

    public record Review(Long orderId, String seller, String buyer, OrderStatus orderStatus, String invoiceNumber,
                         String currency, String source, boolean linkedInvoiceAvailable, List<PurchaseInvoiceMatch.Check> checks,
                         String approvalToken, Instant approvedAt, String approvedBy) {}

    @GetMapping
    @Transactional(readOnly = true)
    public Review review(@PathVariable Long orderId, @RequestAttribute(Constants.ADMIN_STORE) MerchantStore store) {
        return review(order(orderId, store, false), db.find(PurchaseInvoiceReview.class, orderId));
    }

    @GetMapping("/invoice.xml")
    @Transactional(readOnly = true)
    public ResponseEntity<byte[]> invoice(@PathVariable Long orderId, @RequestAttribute(Constants.ADMIN_STORE) MerchantStore store) {
        order(orderId, store, false);
        var review = db.find(PurchaseInvoiceReview.class, orderId);
        if (review == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.APPLICATION_XML)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename("order-" + orderId + "-ap-invoice.xml").build().toString()).body(review.getInvoiceXml());
    }

    @PostMapping(value = "/invoice", headers = "X-AP-Review=1", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Transactional
    public Review attach(@PathVariable Long orderId, @RequestAttribute(Constants.ADMIN_STORE) MerchantStore store,
                         @RequestParam("invoice") MultipartFile upload) throws IOException {
        Order order = order(orderId, store, true);
        try (var stream = upload.getInputStream()) {
            return attach(order, stream.readNBytes(InvoiceRestCall.MAX_XML_BYTES + 1), "Uploaded invoice");
        }
    }

    @PostMapping(value = "/linked-invoice", headers = "X-AP-Review=1")
    @Transactional
    public Review linkedInvoice(@PathVariable Long orderId, @RequestAttribute(Constants.ADMIN_STORE) MerchantStore store) {
        Order order = order(orderId, store, false);
        var reference = SandboxInvoiceReference.parse(order.getEInvoiceId());
        byte[] xml = null;
        String source = "Saved checkout invoice";
        try {
            if (reference != null) {
                xml = archive.originalVrbl(reference);
                source = "Linked TEST archive";
            }
            if (xml == null) {
                var file = CheckoutVrblDraft.find(order);
                if (file != null) {
                    try (var stream = Files.newInputStream(file)) {
                        xml = stream.readNBytes(InvoiceRestCall.MAX_XML_BYTES + 1);
                    }
                    source = reference != null || VertexEInvoiceDocuments.documentId(order.getEInvoiceId()) != null
                            ? "Saved checkout invoice" : DRAFT;
                }
            }
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "The saved invoice could not be loaded. Upload its UBL XML to review it.");
        }
        if (xml == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No linked invoice XML is available. Upload the issued UBL invoice.");
        // Serialize attachments and approvals for this order, including simultaneous first attachments.
        String invoiceLink = order.getEInvoiceId();
        order = order(orderId, store, true);
        db.refresh(order, jakarta.persistence.LockModeType.PESSIMISTIC_WRITE);
        if (!Objects.equals(invoiceLink, order.getEInvoiceId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The linked invoice changed. Reload it before matching.");
        }
        return attach(order, xml, source);
    }

    @PostMapping(value = "/approve", headers = "X-AP-Review=1")
    @Transactional
    public Review approve(@PathVariable Long orderId, @RequestAttribute(Constants.ADMIN_STORE) MerchantStore store,
                          @RequestParam String token, Authentication user) {
        Order order = order(orderId, store, true);
        var saved = db.find(PurchaseInvoiceReview.class, orderId);
        var current = review(order, saved);
        if (current.approvalToken() == null || !current.approvalToken().equals(token)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Run the match again before approving. The order or invoice changed or needs review.");
        }
        if (current.approvedAt() == null) saved.approve(token, user.getName(), Instant.now());
        return review(order, saved);
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, String>> reviewError(ResponseStatusException error) {
        return ResponseEntity.status(error.getStatusCode()).cacheControl(CacheControl.noStore())
                .body(Map.of("message", Objects.toString(error.getReason(), "Purchase review could not be completed.")));
    }

    private Order order(Long orderId, MerchantStore store, boolean lock) {
        Order order = lock ? orders.lockByIdAndStore(orderId, store.getId()) : db.find(Order.class, orderId);
        if (order == null || order.getMerchant() == null || !store.getId().equals(order.getMerchant().getId())
                || order.getDatePurchased() == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Purchase not found in the active store.");
        }
        return order;
    }

    private Review attach(Order order, byte[] xml, String source) {
        compare(order, xml);
        var saved = db.find(PurchaseInvoiceReview.class, order.getId());
        if (saved == null) {
            saved = new PurchaseInvoiceReview(order.getId(), xml, source);
            db.persist(saved);
        } else if (!Arrays.equals(saved.getInvoiceXml(), xml) || !saved.getSource().equals(source)) {
            saved.attach(xml, source);
        }
        return review(order, saved);
    }

    private Review review(Order order, PurchaseInvoiceReview saved) {
        var billing = order.getBilling();
        String buyer = billing == null ? "" : billing.getCompany();
        if ((buyer == null || buyer.isBlank()) && billing != null) {
            buyer = (Objects.toString(billing.getFirstName(), "") + " " + Objects.toString(billing.getLastName(), "")).strip();
        }
        boolean available = SandboxInvoiceReference.parse(order.getEInvoiceId()) != null || CheckoutVrblDraft.find(order) != null;
        if (saved == null) return new Review(order.getId(), order.invoiceSeller().getStorename(), buyer, order.getStatus(),
                null, null, null, available, List.of(), null, null, null);
        var match = compare(order, saved.getInvoiceXml());
        boolean eligible = match.matched() && !DRAFT.equals(saved.getSource()) && order.getStatus() != OrderStatus.CANCELED
                && order.getStatus() != OrderStatus.REFUNDED;
        String token = eligible ? token(saved.getInvoiceXml(), match) : null;
        boolean approved = token != null && token.equals(saved.getApprovedMatch());
        return new Review(order.getId(), order.invoiceSeller().getStorename(), buyer, order.getStatus(), match.invoiceNumber(),
                match.currency(), saved.getSource(), available, match.checks(), token,
                approved ? saved.getApprovedAt() : null, approved ? saved.getApprovedBy() : null);
    }

    private static PurchaseInvoiceMatch.Match compare(Order order, byte[] xml) {
        try {
            return PurchaseInvoiceMatch.compare(order, xml);
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "Upload a readable UBL Invoice XML, up to 128 KB.");
        }
    }

    private static String token(byte[] invoice, PurchaseInvoiceMatch.Match match) {
        try {
            var digest = MessageDigest.getInstance("SHA-256");
            digest.update(invoice);
            return HexFormat.of().formatHex(digest.digest(match.toString().getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is unavailable", e);
        }
    }
}
