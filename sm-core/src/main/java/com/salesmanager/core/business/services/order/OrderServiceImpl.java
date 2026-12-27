package com.salesmanager.core.business.services.order;

import java.io.*;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URL;
import java.net.URLConnection;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.nio.file.Path;
import java.text.SimpleDateFormat;
import java.time.*;
import java.util.*;
import java.util.UUID;
import java.util.stream.Collectors;
import jakarta.inject.Inject;
import jakarta.xml.bind.JAXBContext;
import jakarta.xml.bind.JAXBElement;
import jakarta.xml.bind.JAXBException;
import jakarta.xml.bind.Marshaller;
import javax.xml.datatype.DatatypeConfigurationException;
import javax.xml.datatype.DatatypeFactory;

import com.salesmanager.core.business.repositories.order.orderproduct.OrderProductDownloadRepository;
import com.salesmanager.core.business.services.tax.TaxServiceVtx;

import com.salesmanager.core.business.services.tax.InvoiceRestCall;
import com.salesmanager.core.business.services.tax.CroatiaCheckoutInvoice;
import com.salesmanager.core.business.services.tax.MexicoCheckoutInvoice;
import com.salesmanager.core.model.payments.PaymentType;
import com.salesmanager.core.business.services.tax.SandboxInvoiceReference;
import com.salesmanager.core.business.services.tax.InvoiceMessageReference;
import com.salesmanager.core.business.services.tax.SpainFacturaE;
import com.salesmanager.core.business.services.tax.SandboxInvoiceReference.Route;
import com.salesmanager.core.business.services.tax.VertexEInvoiceDocuments;
import com.salesmanager.core.business.services.tax.FranceFlux;
import com.salesmanager.core.business.services.tax.VertexFranceSandbox;
import com.salesmanager.core.business.services.tax.VertexFranceSandbox.GermanSample;
import com.salesmanager.core.business.services.tax.VertexFranceSandbox.BelgianSample;
import com.salesmanager.core.business.services.tax.VertexFranceSandbox.SlovakSample;
import com.salesmanager.core.business.services.tax.VertexFranceSandbox.MessageStatus;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.DefaultNamespacePrefixMapper;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.commonaggregatecomponents_2.*;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.commonaggregatecomponents_2.LocationType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.invoice_2.InvoiceType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.invoice_2.ObjectFactory;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.commonextensioncomponents_2.*;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.commonbasiccomponents_2.*;


import com.salesmanager.core.business.services.tax.ecosio.vrbl.vertexinc.vrbl.extensioncomponent._1.DocumentReferenceExtensionType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.vertexinc.vrbl.extensioncomponent._1.InvoiceExtensionType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.vertexinc.vrbl.extensioncomponent._1.PaymentTermsExtensionType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.vertexinc.vrbl.extensioncomponent._1.ProcessDetailsType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.vertexinc.vrbl.extensioncomponent._1.RoutingDetailsType;
import com.salesmanager.core.business.services.tax.taxamo.*;
import com.salesmanager.core.business.services.tax.vertex.LineItem;
import com.salesmanager.core.business.services.tax.vertex.VtxTaxCalc;
import com.salesmanager.core.business.services.tax.vertex.VtxTaxItem;
import com.salesmanager.core.business.services.tax.vertex.VtxTaxItem.RetailDeliveryFee;
import com.salesmanager.core.model.catalog.product.description.ProductDescription;
import com.salesmanager.core.model.tax.TaxConfiguration;



import com.salesmanager.core.business.services.common.IntegrationHttpClient;
import org.apache.hc.client5.http.classic.methods.HttpPost;
import org.apache.hc.client5.http.entity.mime.MultipartEntityBuilder;
import org.apache.hc.core5.http.ContentType;
import org.apache.hc.core5.http.io.entity.EntityUtils;
import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.Validate;
import org.jsoup.Jsoup;
import org.slf4j.Logger;
import org.springframework.transaction.support.TransactionOperations;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;


import com.salesmanager.core.business.constants.Constants;
import com.salesmanager.core.business.exception.ServiceException;
import com.salesmanager.core.business.modules.order.InvoiceModule;
import com.salesmanager.core.business.repositories.order.OrderRepository;
import com.salesmanager.core.business.services.catalog.product.ProductService;
import com.salesmanager.core.business.services.catalog.product.availability.ProductStockService;
import com.salesmanager.core.business.services.common.generic.SalesManagerEntityServiceImpl;
import com.salesmanager.core.business.services.customer.CustomerService;
import com.salesmanager.core.business.services.order.ordertotal.OrderTotalService;
import com.salesmanager.core.business.services.payments.PaymentService;
import com.salesmanager.core.business.services.payments.TransactionService;
import com.salesmanager.core.business.services.shipping.ShippingService;
import com.salesmanager.core.business.services.shoppingcart.ShoppingCartService;
import com.salesmanager.core.model.catalog.product.Product;
import com.salesmanager.core.model.catalog.product.price.FinalPrice;
import com.salesmanager.core.model.common.Billing;
import com.salesmanager.core.model.common.InvoiceBuyerType;
import com.salesmanager.core.model.order.CheckoutInvoiceOutcome;
import com.salesmanager.core.model.common.UserContext;
import com.salesmanager.core.model.customer.Customer;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.order.Order;
import com.salesmanager.core.model.order.OrderCriteria;
import com.salesmanager.core.model.order.OrderList;
import com.salesmanager.core.model.order.OrderSummary;
import com.salesmanager.core.model.order.OrderSummaryType;
import com.salesmanager.core.model.order.OrderTotal;
import com.salesmanager.core.model.order.OrderTotalSummary;
import com.salesmanager.core.model.order.OrderTotalType;
import com.salesmanager.core.model.order.OrderTotalVariation;
import com.salesmanager.core.model.order.OrderValueType;
import com.salesmanager.core.model.order.orderproduct.OrderProduct;
import com.salesmanager.core.model.order.orderstatus.OrderStatus;
import com.salesmanager.core.model.order.orderstatus.OrderStatusHistory;
import com.salesmanager.core.model.payments.Payment;
import com.salesmanager.core.model.payments.Transaction;
import com.salesmanager.core.model.payments.TransactionType;
import com.salesmanager.core.model.reference.language.Language;
import com.salesmanager.core.model.shipping.ShippingConfiguration;
import com.salesmanager.core.model.shoppingcart.ShoppingCart;
import com.salesmanager.core.model.shoppingcart.ShoppingCartItem;


@Service("orderService")
public class OrderServiceImpl  extends SalesManagerEntityServiceImpl<Long, Order> implements OrderService {

    private static final Logger LOGGER = LoggerFactory.getLogger(OrderServiceImpl.class);

    @Inject
    private VertexEInvoiceDocuments electronicInvoices;

    @Inject
    private VertexFranceSandbox franceSandbox;

    @Inject
    private InvoiceModule invoiceModule;

    @Inject
    private ShippingService shippingService;

    @Inject
    private PaymentService paymentService;

    @Inject
    private ProductService productService;

    @Inject
    private ProductStockService productStock;

    @Inject
    private TransactionOperations orderTransactions;

    @Inject
    private TaxServiceVtx taxService;

    @Inject
    private InvoiceClassificationCatalog invoiceCodes;

    @Inject
    private CustomerService customerService;

    @Inject
    private ShoppingCartService shoppingCartService;

    @Inject
    private TransactionService transactionService;

    @Inject
    private OrderTotalService orderTotalService;

        private final OrderRepository orderRepository;

    @Inject
    public OrderServiceImpl(OrderRepository orderRepository,
OrderProductDownloadRepository orderProductDownloadRepository) {
        super(orderRepository);
        this.orderRepository = orderRepository;
    }

    @Override
    @org.springframework.transaction.annotation.Transactional
    public boolean linkFranceSandboxInvoice(Long orderId, MerchantStore store, UUID messageId) {
        return linkFranceSandboxInvoice(orderId, store, messageId, null);
    }

    @Override
    @org.springframework.transaction.annotation.Transactional
    public boolean linkFranceSandboxInvoice(Long orderId, MerchantStore store, UUID messageId, String restCall) {
        return linkFranceSandboxInvoice(orderId, store, new SandboxInvoiceReference(Route.FRANCE_PEPPOL, messageId), restCall);
    }

    @Override
    @org.springframework.transaction.annotation.Transactional
    public boolean linkFranceSandboxInvoice(Long orderId, MerchantStore store, SandboxInvoiceReference sample, String restCall) {
        if (sample.route() != Route.FRANCE_PEPPOL) return false;
        UUID messageId = sample.messageId();
        Order order = orderRepository.lockByIdAndStore(orderId, store.getId());
        if (order == null
                || !EInvoiceRouting.domesticFranceBusiness(order, EInvoiceRouting.domesticCountry(order, store, null))) {
            return false;
        }
        String reference = sample.storedValue();
        if (reference.equals(order.getEInvoiceId())) {
            return true;
        }
        if (StringUtils.isNotBlank(order.getEInvoiceId())) {
            return false;
        }
        order.setEInvoiceId(reference);
        order.setEInvoiceRestCall(restCall);
        String details = "Sandbox sample linked to order #%d for store %s. Profile %s. Receiver %s."
                .formatted(orderId, store.getCode(), sample.profileName(), Route.FRANCE_PEPPOL.receiver());
        if (order.getTotal() != null && order.getCurrency() != null) {
            details += " Order total " + order.getTotal().toPlainString() + " " + order.getCurrency().getCode() + ".";
        }
        appendSandboxHistory(order, messageId, "LINKED", details);
        return true;
    }

    @Override
    @org.springframework.transaction.annotation.Transactional
    public void recordFranceSandboxStatus(Long orderId, MerchantStore store, UUID messageId, MessageStatus status) {
        recordSandboxStatus(orderId, store, new SandboxInvoiceReference(Route.FRANCE_PEPPOL, messageId), status);
    }

    @Override
    @org.springframework.transaction.annotation.Transactional
    public boolean linkGermanSandboxInvoice(Long orderId, MerchantStore store, GermanSample sample) {
        Order order = orderRepository.lockByIdAndStore(orderId, store.getId());
        var reference = sample.reference();
        if (order == null || !reference.route().germany()
                || !"DE".equals(EInvoiceRouting.domesticCountry(order, store, null))) {
            return false;
        }
        Billing billing = order.getBilling();
        boolean matchesBuyer = reference.route() == Route.GERMANY_B2B
                ? billing.getBuyerType() == InvoiceBuyerType.BUSINESS && EInvoiceRouting.verifiedBusiness(billing)
                : billing.getBuyerType() == InvoiceBuyerType.PUBLIC_AUTHORITY && EInvoiceRouting.businessNamed(billing)
                    && GermanyInvoice.validLeitwegId(billing.getLeitwegId());
        if (!matchesBuyer) return false;
        return linkPeppolSample(order, reference, sample.invoiceId(), sample.status());
    }

    @Override
    @org.springframework.transaction.annotation.Transactional
    public boolean linkBelgianSandboxInvoice(Long orderId, MerchantStore store, BelgianSample sample) {
        Order order = orderRepository.lockByIdAndStore(orderId, store.getId());
        var reference = sample.reference();
        if (order == null || !reference.route().belgium()
                || !"BE".equals(EInvoiceRouting.domesticCountry(order, store, null))
                || !StringUtils.defaultString(order.getCustomerEmailAddress()).toLowerCase(Locale.ROOT).endsWith("@example.test")) {
            return false;
        }
        Billing billing = order.getBilling();
        boolean matchesBuyer = reference.route() == Route.BELGIUM_B2B
                ? billing.getBuyerType() == InvoiceBuyerType.BUSINESS && EInvoiceRouting.verifiedBusiness(billing)
                    && BelgiumInvoice.validVat(billing.getVatNumber())
                    && PeppolOrderInvoice.compact(billing.getVatNumber()).equals(PeppolOrderInvoice.compact(sample.buyerVat()))
                : billing.getBuyerType() == InvoiceBuyerType.PUBLIC_AUTHORITY && EInvoiceRouting.businessNamed(billing)
                    && StringUtils.isNotBlank(sample.buyerReference())
                    && sample.buyerReference().equals(StringUtils.trimToEmpty(billing.getBuyerReference()));
        if (!matchesBuyer || !Objects.equals(sample.buyerScheme(), billing.getPeppolScheme())
                || !Objects.equals(sample.buyerEndpoint(), billing.getPeppolEndpoint())) {
            return false;
        }
        return linkPeppolSample(order, reference, sample.invoiceId(), sample.status());
    }

    @Override
    @org.springframework.transaction.annotation.Transactional
    public boolean linkSlovakSandboxInvoice(Long orderId, MerchantStore store, SlovakSample sample) {
        var reference = sample.reference();
        Order order = orderRepository.lockByIdAndStore(orderId, store.getId());
        if (order == null || reference.route() != Route.SLOVAKIA_B2B
                || !"SK".equals(EInvoiceRouting.domesticCountry(order, store, null))
                || !StringUtils.endsWithIgnoreCase(order.getCustomerEmailAddress(), "@example.test")) {
            return false;
        }
        var buyer = order.getBilling();
        return buyer.getBuyerType() == InvoiceBuyerType.BUSINESS && EInvoiceRouting.businessNamed(buyer)
                && StringUtils.isBlank(buyer.getVatNumber()) && SlovakiaInvoice.DIC_SCHEME.equals(buyer.getPeppolScheme())
                && sample.buyerDic().equals(buyer.getPeppolEndpoint())
                && linkPeppolSample(order, reference, sample.invoiceId(), sample.status());
    }

    private boolean linkPeppolSample(Order order, SandboxInvoiceReference reference, String invoiceId, MessageStatus status) {
        if (reference.storedValue().equals(order.getEInvoiceId())) {
            appendSandboxStatus(order, reference, status);
            return true;
        }
        if (StringUtils.isNotBlank(order.getEInvoiceId())) return false;
        order.setEInvoiceId(reference.storedValue());
        appendSandboxHistory(order, reference.messageId(), "LINKED",
                "%s sandbox sample %s linked to order #%d for store %s. Profile %s. Receiver %s."
                        .formatted(reference.route().label(), invoiceId, order.getId(), order.getMerchant().getCode(),
                                reference.profileName(), reference.route().receiver()));
        appendSandboxStatus(order, reference, status);
        return true;
    }

    @Override
    @org.springframework.transaction.annotation.Transactional
    public void recordSandboxStatus(Long orderId, MerchantStore store, SandboxInvoiceReference reference, MessageStatus status) {
        Order order = orderRepository.lockByIdAndStore(orderId, store.getId());
        if (order != null && reference.equals(SandboxInvoiceReference.parse(order.getEInvoiceId()))) {
            appendSandboxStatus(order, reference, status);
        }
    }

    @Override
    public List<OrderStatusHistory> getSandboxStatusHistory(Long orderId, MerchantStore store) {
        return orderRepository.findSandboxStatusHistory(orderId, store.getId());
    }

    @Override
    public Order findLatestCheckoutInvoice(MerchantStore store) {
        return orderRepository.findCheckoutInvoices(store.getId(), PageRequest.of(0, 1)).stream().findFirst().orElse(null);
    }

    private void appendSandboxStatus(Order order, SandboxInvoiceReference reference, MessageStatus status) {
        String lastEvent = order.getOrderHistory().stream()
                .map(OrderStatusHistory::getEinvoiceEvent)
                .filter(Objects::nonNull)
                .reduce((previous, current) -> current)
                .orElse(null);
        if (status.name().equals(lastEvent) || (!status.terminal() && MessageStatus.isTerminalEvent(lastEvent))) {
            return;
        }
        String route = reference.route().customerRevisit() ? reference.route().label() + " · " : "";
        appendSandboxHistory(order, reference.messageId(), status.name(), route + status.label() + " (" + status.name() + ").");
    }

    private void appendSandboxHistory(Order order, UUID messageId, String event, String details) {
        appendInvoiceHistory(order, event, details + " Vertex message " + messageId + ".");
    }

    private void appendInvoiceHistory(Order order, String event, String details) {
        OrderStatusHistory history = new OrderStatusHistory();
        history.setOrder(order);
        history.setStatus(order.getStatus());
        history.setDateAdded(new Date());
        history.setCustomerNotified(0);
        history.setEinvoiceEvent(event);
        history.setComments(details);
        order.getOrderHistory().add(history);
    }

    @Override
    public void addOrderStatusHistory(Order order, OrderStatusHistory history) throws ServiceException {
        order.getOrderHistory().add(history);
        history.setOrder(order);
        update(order);
    }

    @Override
    public Order processOrder(Order order, Customer customer, List<ShoppingCartItem> items, OrderTotalSummary summary, Payment payment, MerchantStore store) throws ServiceException {

    	return process(order, customer, items, summary, payment, null, store);
    }

    @Override
    public Order processOrder(Order order, Customer customer, List<ShoppingCartItem> items, OrderTotalSummary summary, Payment payment, Transaction transaction, MerchantStore store) throws ServiceException {

    	return process(order, customer, items, summary, payment, transaction, store);
    }

	private Order process(Order order, Customer customer, List<ShoppingCartItem> items, OrderTotalSummary summary, Payment payment, Transaction transaction, MerchantStore store) throws ServiceException {

    	Validate.notNull(order, "Order cannot be null");
    	Validate.notNull(customer, "Customer cannot be null (even if anonymous order)");
    	Validate.notEmpty(items, "ShoppingCart items cannot be null");
    	Validate.notNull(payment, "Payment cannot be null");
    	Validate.notNull(store, "MerchantStore cannot be null");
    	Validate.notNull(summary, "Order total Summary cannot be null");

    	UserContext context = UserContext.getCurrentInstance();
    	if(context != null) {
    		String ipAddress = context.getIpAddress();
    		if(!StringUtils.isBlank(ipAddress)) {
    			order.setIpAddress(ipAddress);
    		}
    	}


        Map<Product, Long> quantities = new LinkedHashMap<>();
        boolean containsVirtualProduct = false;
        Map<String, String> localizedNames = new HashMap<>();
        for (ShoppingCartItem item : items) {
            Product product = productService.getById(item.getProductId());
            Integer quantity = item.getQuantity();
            if (quantity == null || quantity <= 0 || product == null || product.getMerchantStore() == null
                    || !Objects.equals(product.getMerchantStore().getId(), store.getId())) {
                throw new ServiceException(ServiceException.EXCEPTION_INVENTORY_MISMATCH);
            }
            quantities.merge(product, quantity.longValue(), Long::sum);
            containsVirtualProduct |= product.isProductVirtual();
            var description = invoiceProductDescription(product, customer.getDefaultLanguage());
            if (description != null && StringUtils.isNotBlank(description.getName()) && StringUtils.isNotBlank(product.getSku())) {
                localizedNames.put(product.getSku(), description.getName());
            }
        }

        // Resolve again from the authoritative order lines before stock, payment and external invoice calls.
        resolveInvoiceProducts(order, store, summary);
        ServiceException placementError = orderTransactions.execute(status -> {
            try {
                productStock.deduct(quantities);
                placeOrder(order, customer, items, payment, transaction, store);
                return null;
            } catch (ServiceException error) {
                status.setRollbackOnly();
                return error;
            }
        });
        if (placementError != null) {
            throw placementError;
        }

        for (OrderProduct orderProduct : order.getOrderProducts()) {
            String localizedName = localizedNames.get(orderProduct.getSku());
            if (localizedName != null) orderProduct.setProductName(localizedName);
        }
        //Do an invoice call to vertex
        VtxTaxCalc vtxEngineCalculation = taxService.commitTax(order, customer, store, summary);
       // ArrayList<LineItem> vtxLineItems =vtxEngineCalculation.data.getlineItems();
        //create an invoice with Taxamo
        String urlInvoice = createInvoice(order, customer, vtxEngineCalculation.data.getlineItems(), store,
                summary.getTaxDateOverride());
        processElectronicInvoice(order, customer, vtxEngineCalculation, order.invoiceSeller(), urlInvoice, containsVirtualProduct);
        order.setInvoiceUrl(urlInvoice);
        this.update(order);
        return order;
    }

    private void resolveInvoiceProducts(Order order, MerchantStore storefront, OrderTotalSummary summary) throws ServiceException {
        var billing = order.getBilling();
        if (billing == null || order.getInvoiceLineCodes() != null) return;
        var country = EInvoiceRouting.countryCode(billing.getCountry());
        var buyer = billing.getBuyerType();
        // These two renderers also accept domestic business orders without the storefront buyer-type field.
        if (buyer == null && EInvoiceRouting.businessNamed(billing)
                && ("HR".equals(country) || ("MX".equals(country) && MexicoCheckoutInvoice.validRfc(billing.getVatNumber())))) {
            buyer = InvoiceBuyerType.BUSINESS;
        }
        if (InvoiceClassificationRule.forRoute(country, buyer) == null) return;
        var seller = taxService.checkoutInvoiceSeller(storefront);
        if (seller == null || !country.equals(EInvoiceRouting.domesticCountry(order, seller, null))) return;
        var selection = invoiceCodes.resolve(storefront, seller, country, buyer, taxService.getTaxConfiguration(seller),
                order.getOrderProducts().stream().map(OrderProduct::getSku).toList(), summary, order.getShippingModuleCode());
        if (selection != null) {
            billing.setBuyerType(buyer);
            order.setInvoiceMerchant(seller);
            order.setInvoiceLineCodes(selection.snapshot());
            if (selection.rule() == InvoiceClassificationRule.HR && summary != null
                    && summary.getInvoiceExchangeRate() != null && "EUR".equals(summary.getCurrency())) {
                if (summary.getTotal() == null || order.getTotal() == null || summary.getTotal().compareTo(order.getTotal()) != 0) {
                    throw new IllegalArgumentException("The Croatian invoice quote no longer matches the order.");
                }
                order.setInvoiceExchangeRate(summary.getInvoiceExchangeRate());
            }
        }
    }

    private void processElectronicInvoice(Order order, Customer customer, VtxTaxCalc vtxEngineCalculation,
                                          MerchantStore store, String urlInvoice, boolean containsVirtualProduct) throws ServiceException {
        TaxConfiguration invoiceConfiguration = taxService.getTaxConfiguration(store);
        if (order.getBilling() != null && order.getBilling().getBuyerType() == InvoiceBuyerType.PUBLIC_AUTHORITY
                && !CheckoutInvoiceOptions.forSeller(EInvoiceRouting.domesticCountry(order, store, vtxEngineCalculation),
                        invoiceConfiguration).government()) {
            // Never fall back to a business or legacy invoice for an explicit public-authority order.
            LOGGER.warn("No eligible government invoice route for order {}", order.getId());
            return;
        }
        String invoiceCountry = EInvoiceRouting.configuredCountry(order, store, vtxEngineCalculation);
        boolean testCheckout = invoiceConfiguration != null && invoiceConfiguration.isPeppolCheckoutSandbox();
        boolean franceB2b = EInvoiceRouting.franceB2bPreview(order, invoiceCountry, invoiceConfiguration)
                || (testCheckout && EInvoiceRouting.domesticFranceBusiness(order, invoiceCountry));
        if (StringUtils.isBlank(order.getEInvoiceId())) {
            if (CountryProfileInvoice.supports(EInvoiceRouting.countryCode(store.getCountry()))) {
                if (!containsVirtualProduct) {
                    try {
                        String reference = createCountryProfileInvoice(order, customer, vtxEngineCalculation, store, invoiceConfiguration);
                        rememberPeppolSubmission(order, reference);
                    } catch (IOException | RuntimeException e) {
                        recordInvoiceFailure(order, testCheckout);
                        LOGGER.warn("Country profile invoice failed for order {}", order.getId(), e);
                    }
                }
            } else if (croatiaBusinessOrder(order, store)) {
                if (invoiceConfiguration != null && (invoiceConfiguration.isCroatiaCheckoutSandbox()
                        || invoiceConfiguration.isCroatiaCheckoutPreview())) {
                    var reference = submitCroatiaOrder(order, customer, vtxEngineCalculation, store, invoiceConfiguration);
                    if (reference != null) {
                        order.setEInvoiceId(reference.storedValue());
                        appendSandboxHistory(order, reference.messageId(), null, "Submitted Croatia checkout invoice to the Vertex sandbox.");
                    }
                }
            } else if (invoiceConfiguration != null && (invoiceConfiguration.isMexicoCheckoutSandbox()
                    || invoiceConfiguration.isMexicoCheckoutPreview())
                    && "MX".equals(EInvoiceRouting.countryCode(store.getCountry()))) {
                if (!containsVirtualProduct) {
                    var receipt = submitMexicoOrder(order, customer, vtxEngineCalculation, store, invoiceConfiguration);
                    if (receipt != null) {
                        order.setEInvoiceId(new SandboxInvoiceReference(MexicoCheckoutInvoice.route(order.getBilling().getBuyerType()),
                                receipt.messageId(), receipt.salesAccount()).storedValue());
                        order.setEInvoiceRestCall(receipt.restCall());
                        appendSandboxHistory(order, receipt.messageId(), null, "Submitted Mexico CFDI checkout invoice to Vertex TEST.");
                    }
                }
            } else if (PeppolCheckoutInvoice.handles(order, store, invoiceConfiguration)) {
                if (!containsVirtualProduct) {
                    try {
                        String reference = createPeppolCheckoutInvoice(order, customer, vtxEngineCalculation, store, urlInvoice,
                                null, invoiceConfiguration, invoiceConfiguration.isPeppolCheckoutSandbox());
                        rememberPeppolSubmission(order, reference);
                    } catch (RuntimeException e) {
                        recordInvoiceFailure(order, testCheckout);
                        LOGGER.warn("Peppol checkout invoice failed for order {}", order.getId(), e);
                    }
                }
            } else if (SlovakiaInvoice.handles(order, store, invoiceConfiguration)) {
                if (!containsVirtualProduct && SlovakiaInvoice.eligible(order, store, vtxEngineCalculation, invoiceConfiguration)) {
                    try {
                        rememberPeppolSubmission(order, createElectronicInvoice(order, customer, vtxEngineCalculation, store, urlInvoice,
                                SlovakiaInvoice.PREVIEW_DIRECTORY, invoiceConfiguration, false, SlovakiaInvoice.RECEIVER,
                                testCheckout ? SlovakiaInvoice.route(order) : null));
                    } catch (RuntimeException e) {
                        recordInvoiceFailure(order, testCheckout);
                        LOGGER.warn("Slovakia VRBL preview failed for order {}", order.getId(), e);
                    }
                }
            } else if (BelgiumInvoice.handles(order)) {
                if (!containsVirtualProduct && BelgiumInvoice.eligible(order, store, vtxEngineCalculation, invoiceConfiguration)) {
                    try {
                        Route route = order.getBilling().getBuyerType() == InvoiceBuyerType.PUBLIC_AUTHORITY
                                ? Route.BELGIUM_B2G : Route.BELGIUM_B2B;
                        rememberPeppolSubmission(order, createElectronicInvoice(order, customer, vtxEngineCalculation, store, urlInvoice,
                                Path.of("belgium-invoice-preview"), invoiceConfiguration, false, BelgiumInvoice.RECEIVER,
                                testCheckout ? route : null));
                    } catch (RuntimeException e) {
                        recordInvoiceFailure(order, testCheckout);
                        LOGGER.warn("Belgium VRBL preview failed for order {}", order.getId(), e);
                    }
                }
            } else if (GermanyInvoice.handles(order)) {
                if (!containsVirtualProduct && order.getBilling().getBuyerType() != null) {
                    try {
                        String receiver = GermanyInvoice.receiver(order, store, vtxEngineCalculation, invoiceConfiguration);
                        if (receiver != null && GermanyInvoice.supportsTax(vtxEngineCalculation)) {
                            Route route = GermanyInvoice.B2G_RECEIVER.equals(receiver) ? Route.GERMANY_B2G : Route.GERMANY_B2B;
                            rememberPeppolSubmission(order, createElectronicInvoice(order, customer, vtxEngineCalculation, store, urlInvoice,
                                    Path.of("germany-invoice-preview"), invoiceConfiguration, false, receiver,
                                    testCheckout ? route : null));
                        }
                    } catch (RuntimeException e) {
                        recordInvoiceFailure(order, testCheckout);
                        LOGGER.warn("Germany VRBL preview failed for order {}", order.getId(), e);
                    }
                }
            } else if (franceB2b) {
                try {
                    if (containsVirtualProduct) {
                        LOGGER.warn("France B2B goods invoicing skipped for order {} containing a virtual product", order.getId());
                    } else {
                        rememberPeppolSubmission(order, createElectronicInvoice(order, customer, vtxEngineCalculation, store, urlInvoice,
                                Path.of("france-b2b-preview"), invoiceConfiguration, true, null,
                                testCheckout ? Route.FRANCE_CHECKOUT : null));
                    }
                } catch (RuntimeException e) {
                    recordInvoiceFailure(order, testCheckout);
                    LOGGER.warn("France B2B VRBL preview failed for order {}", order.getId(), e);
                }
            } else if (invoiceCountry != null && !"FR".equals(invoiceCountry) && !"IE".equals(invoiceCountry) && !"GR".equals(invoiceCountry)
                    && !"PT".equals(invoiceCountry) && !"RO".equals(invoiceCountry) && !"RS".equals(invoiceCountry) && !"MX".equals(invoiceCountry) && !"DK".equals(invoiceCountry)
                    && !"IS".equals(invoiceCountry) && !"SK".equals(invoiceCountry) && !"AU".equals(invoiceCountry) && !"JP".equals(invoiceCountry)
                    && !"AE".equals(invoiceCountry) && !getHardcodedValue(invoiceCountry, "Sender").isEmpty()) {
                order.setEInvoiceId(createElectronicInvoice(order, customer, vtxEngineCalculation, store,
                        urlInvoice, Path.of("."), invoiceConfiguration, false, null));
            } else if (EInvoiceRouting.verifiedBusiness(order.getBilling())) {
                LOGGER.warn("Order {} has no configured e-invoice route for its B2B transaction", order.getId());
            }
        }
    }

    private void placeOrder(Order order, Customer customer, List<ShoppingCartItem> items, Payment payment,
            Transaction transaction, MerchantStore store) throws ServiceException {
        //first process payment
        Transaction processTransaction = paymentService.processPayment(customer, store, payment, items, order);

        if(order.getOrderHistory()==null || order.getOrderHistory().size()==0 || order.getStatus()==null) {
            OrderStatus status = order.getStatus();
            if(status==null) {
                status = OrderStatus.ORDERED;
                order.setStatus(status);
            }
            Set<OrderStatusHistory> statusHistorySet = new HashSet<OrderStatusHistory>();
            OrderStatusHistory statusHistory = new OrderStatusHistory();
            statusHistory.setStatus(status);
            statusHistory.setDateAdded(new Date());
            statusHistory.setOrder(order);
            statusHistorySet.add(statusHistory);
            order.setOrderHistory(statusHistorySet);

        }

        if(customer.getId()==null || customer.getId()==0) {
          customerService.create(customer);
        }

        order.setCustomerId(customer.getId());
        this.create(order); //This is where 100 is being set

        if(transaction!=null) {
            transaction.setOrder(order);
            if(transaction.getId()==null || transaction.getId()==0) {
                transactionService.create(transaction);
            } else {
                transactionService.update(transaction);
            }
        }

        if(processTransaction!=null) {
            processTransaction.setOrder(order);
            if(processTransaction.getId()==null || processTransaction.getId()==0) {
                transactionService.create(processTransaction);
            } else {
                transactionService.update(processTransaction);
            }
        }
    }

    private void rememberPeppolSubmission(Order order, String reference) {
        if (reference == null) return;
        var sandbox = SandboxInvoiceReference.parse(reference);
        order.setEInvoiceId(reference);
        appendSandboxHistory(order, sandbox.messageId(), null,
                "Submitted " + sandbox.route().label() + " checkout invoice to the Vertex sandbox.");
    }

    private void recordInvoiceFailure(Order order, boolean submittedToVertex) {
        if (submittedToVertex) {
            appendInvoiceHistory(order, CheckoutInvoiceOutcome.SUBMISSION_FAILED.name(), "Electronic invoice submission could not be confirmed.");
        }
    }

    private OrderTotalSummary caculateOrder(OrderSummary summary, Customer customer, final MerchantStore store, final Language language) throws Exception {

        OrderTotalSummary totalSummary = new OrderTotalSummary();
        totalSummary.setTaxDateOverride(summary.getTaxDateOverride());
        totalSummary.setBusinessCustomer(summary.getBusinessCustomer());
        List<OrderTotal> orderTotals = new ArrayList<OrderTotal>();
        Map<String,OrderTotal> otherPricesTotals = new HashMap<String,OrderTotal>();

        ShippingConfiguration shippingConfiguration = null;
        BigDecimal grandTotal = new BigDecimal(0);
        grandTotal.setScale(2, RoundingMode.HALF_UP);

        //price by item
        /**
         * qty * price
         * subtotal
         */
        BigDecimal subTotal = new BigDecimal(0);
        subTotal.setScale(2, RoundingMode.HALF_UP);
        for(ShoppingCartItem item : summary.getProducts()) {

            BigDecimal st = item.getItemPrice().multiply(new BigDecimal(item.getQuantity()));
            item.setSubTotal(st);
            subTotal = subTotal.add(st);
            //Other prices
            FinalPrice finalPrice = item.getFinalPrice();
            if(finalPrice!=null) {
                List<FinalPrice> otherPrices = finalPrice.getAdditionalPrices();
                if(otherPrices!=null) {
                    for(FinalPrice price : otherPrices) {
                        if(!price.isDefaultPrice()) {
                            OrderTotal itemSubTotal = otherPricesTotals.get(price.getProductPrice().getCode());

                            if(itemSubTotal==null) {
                                itemSubTotal = new OrderTotal();
                                itemSubTotal.setModule(Constants.OT_ITEM_PRICE_MODULE_CODE);
                                itemSubTotal.setTitle(Constants.OT_ITEM_PRICE_MODULE_CODE);
                                itemSubTotal.setOrderTotalCode(price.getProductPrice().getCode());
                                itemSubTotal.setOrderTotalType(OrderTotalType.PRODUCT);
                                itemSubTotal.setSortOrder(0);
                                otherPricesTotals.put(price.getProductPrice().getCode(), itemSubTotal);
                            }

                            BigDecimal orderTotalValue = itemSubTotal.getValue();
                            if(orderTotalValue==null) {
                                orderTotalValue = new BigDecimal(0);
                                orderTotalValue.setScale(2, RoundingMode.HALF_UP);
                            }

                            orderTotalValue = orderTotalValue.add(price.getFinalPrice());
                            itemSubTotal.setValue(orderTotalValue);
                            if(price.getProductPrice().getProductPriceType().name().equals(OrderValueType.ONE_TIME)) {
                                subTotal = subTotal.add(price.getFinalPrice());
                            }
                        }
                    }
                }
            }
        }

        //only in order page, otherwise invokes too many processing
        if(
        		OrderSummaryType.ORDERTOTAL.name().equals(summary.getOrderSummaryType().name()) ||
        		OrderSummaryType.SHOPPINGCART.name().equals(summary.getOrderSummaryType().name())

        		) {

	        //Post processing order total variation modules for sub total calculation - drools, custom modules
	        //may affect the sub total
	        OrderTotalVariation orderTotalVariation = orderTotalService.findOrderTotalVariation(summary, customer, store, language);

	        int currentCount = 10;

	        if(CollectionUtils.isNotEmpty(orderTotalVariation.getVariations())) {
	        	for(OrderTotal variation : orderTotalVariation.getVariations()) {
	        		variation.setSortOrder(currentCount++);
	        		orderTotals.add(variation);
	        		subTotal = subTotal.subtract(variation.getValue());
	        	}
	        }

        }


        totalSummary.setSubTotal(subTotal);
        grandTotal=grandTotal.add(subTotal);

        OrderTotal orderTotalSubTotal = new OrderTotal();
        orderTotalSubTotal.setModule(Constants.OT_SUBTOTAL_MODULE_CODE);
        orderTotalSubTotal.setOrderTotalType(OrderTotalType.SUBTOTAL);
        orderTotalSubTotal.setOrderTotalCode("order.total.subtotal");
        orderTotalSubTotal.setTitle(Constants.OT_SUBTOTAL_MODULE_CODE);
        orderTotalSubTotal.setSortOrder(5);
        orderTotalSubTotal.setValue(subTotal);

        orderTotals.add(orderTotalSubTotal);


        //shipping
        OrderTotal shippingSubTotal = null;
        if(summary.getShippingSummary()!=null) {


	            shippingSubTotal = new OrderTotal();
	            shippingSubTotal.setModule(Constants.OT_SHIPPING_MODULE_CODE);
	            shippingSubTotal.setOrderTotalType(OrderTotalType.SHIPPING);
	            shippingSubTotal.setOrderTotalCode("order.total.shipping");
	            shippingSubTotal.setTitle(Constants.OT_SHIPPING_MODULE_CODE);
	            shippingSubTotal.setSortOrder(100);
	            orderTotals.add(shippingSubTotal);

            if(!summary.getShippingSummary().isFreeShipping()) {
                shippingSubTotal.setValue(summary.getShippingSummary().getShipping());
                grandTotal=grandTotal.add(summary.getShippingSummary().getShipping());
            } else {
                shippingSubTotal.setValue(new BigDecimal(0));
                grandTotal=grandTotal.add(new BigDecimal(0));
            }

            //check handling fees
            shippingConfiguration = shippingService.getShippingConfiguration(store);
            if(summary.getShippingSummary().getHandling()!=null && summary.getShippingSummary().getHandling().doubleValue()>0) {
                if(shippingConfiguration.getHandlingFees()!=null && shippingConfiguration.getHandlingFees().doubleValue()>0) {
                    OrderTotal handlingubTotal = new OrderTotal();
                    handlingubTotal.setModule(Constants.OT_HANDLING_MODULE_CODE);
                    handlingubTotal.setOrderTotalType(OrderTotalType.HANDLING);
                    handlingubTotal.setOrderTotalCode("order.total.handling");
                    handlingubTotal.setTitle(Constants.OT_HANDLING_MODULE_CODE);
                    //handlingubTotal.setText("order.total.handling");
                    handlingubTotal.setSortOrder(120);
                    handlingubTotal.setValue(summary.getShippingSummary().getHandling());
                    orderTotals.add(handlingubTotal);
                    grandTotal=grandTotal.add(summary.getShippingSummary().getHandling());
                }
            }
        }

        //tax
        //List<TaxItem> taxes = taxService.calculateTax(summary, customer, store, language);
        VtxTaxCalc vtxTaxCalc= taxService.calculateTax(summary, customer, store, language);//TODO DJR call vertex Oseries for quotation to be printed in the UI

        ArrayList<LineItem> vtxLineItems=null;
        if (vtxTaxCalc != null && vtxTaxCalc.data != null) {
            vtxLineItems = vtxTaxCalc.data.getlineItems();
            totalSummary.recordTaxRouting(vtxTaxCalc.taxRouting);
        }

        int totalSortOrder = 500;
        if (vtxLineItems!=null && !vtxLineItems.isEmpty()) {
            int taxCount = 200;
            BigDecimal totalTaxes = BigDecimal.ZERO;
            Map<RetailDeliveryFee, BigDecimal> retailDeliveryFees = new EnumMap<>(RetailDeliveryFee.class);
            for (LineItem vtxItem : vtxLineItems) {

                // Ordering of Product First, then Tax line items
                OrderTotal taxLine = new OrderTotal();
                taxLine.setModule(Constants.OT_TAX_MODULE_CODE);
                taxLine.setOrderTotalType(OrderTotalType.TAX);
                taxLine.setTitle(Constants.OT_TAX_MODULE_CODE);
                taxLine.setText(vtxItem.product.value);
                taxLine.setSortOrder(taxCount);
                taxCount++;
                taxLine.setOrderTotalCode((vtxItem.product.productClass+"("+vtxItem.product.value + ") - TOTAL ITEM TAX"));
                orderTotals.add(taxLine);
                OrderTotal itemTaxLine = taxLine;
                BigDecimal itemTax = vtxItem.totalTax;


                if (vtxItem.taxes != null && !vtxItem.taxes.isEmpty()) {
                    for (VtxTaxItem vtxItemtax : vtxItem.taxes) {
                        if (vtxItemtax == null) continue;
                        BigDecimal amount = BigDecimal.valueOf(vtxItemtax.calculatedTax);
                        RetailDeliveryFee fee = vtxItemtax.chargedRetailDeliveryFee();
                        if (fee != null) {
                            retailDeliveryFees.merge(fee, amount, BigDecimal::add);
                            itemTax = itemTax.subtract(amount);
                            continue;
                        }
                        if (vtxItemtax.imposition != null) {
                            taxLine = new OrderTotal();
                            taxLine.setModule(Constants.OT_TAX_MODULE_CODE);
                            taxLine.setOrderTotalType(OrderTotalType.TAX);
                            taxLine.setTitle(Constants.OT_TAX_MODULE_CODE);
                            taxLine.setText(Constants.OT_TAX_MODULE_CODE + "-" + taxCount);
                            taxLine.setSortOrder(taxCount);
                            taxCount++;

                            taxLine.setOrderTotalCode(vtxItemtax.checkoutLabel());

                            taxLine.setValue(amount);
                            orderTotals.add(taxLine);
                        }
                    }


                }
                itemTaxLine.setValue(itemTax);
                totalTaxes = totalTaxes.add(itemTax);
                // Vertex has already removed this tax from the line's extended price.
                // Show net rows, but keep the original gross inputs for the tax commit.
                if (vtxItem.taxIncludedIndicator && itemTax.signum() != 0) {
                    if (shippingSubTotal != null && "SHIPPING".equals(vtxItem.product.productClass)
                            && "SHIPPING".equals(vtxItem.product.value)) {
                        totalSummary.setGrossShipping(shippingSubTotal.getValue());
                        shippingSubTotal.setValue(shippingSubTotal.getValue().subtract(itemTax));
                    } else {
                        subTotal = subTotal.subtract(itemTax);
                        orderTotalSubTotal.setValue(subTotal);
                        totalSummary.setSubTotal(subTotal);
                    }
                    grandTotal = grandTotal.subtract(itemTax);
                }
            }
            OrderTotal taxLine = new OrderTotal();
            taxLine.setModule(Constants.OT_TAX_MODULE_CODE);
            taxLine.setOrderTotalType(OrderTotalType.TAX);


            String country = customer.getBilling().getCountry().getIsoCode().toString();
            String zone = billingRegion(customer.getBilling());

            if (country.equals("US")) {
                taxLine.setTitle("Total" + Constants.OT_TAX_MODULE_CODE);
                taxLine.setText("Tax");
                taxLine.setOrderTotalCode("TAX");
            } else if (country.equals("CA")) {
                taxLine.setTitle("Total" + Constants.OT_TAX_MODULE_CODE);
                taxLine.setText("GST/HST");
                taxLine.setOrderTotalCode("GST/HST");
            } else {

                if ("true".equals(customer.getBilling().getIsVatValid())) {
                    taxLine.setTitle("VAT_VALID");
                    taxLine.setText("VAT_VALID");
                } else {
                    taxLine.setTitle("VAT_INVALID");
                    taxLine.setText("VAT_INVALID");
                }

                taxLine.setOrderTotalCode("VAT TOTAL");
            }


            taxLine.setSortOrder(taxCount);
            taxCount++;
            taxLine.setValue(totalTaxes);
            orderTotals.add(taxLine);

            grandTotal = grandTotal.add(totalTaxes);
            totalSummary.setTaxTotal(totalTaxes);
            for (Map.Entry<RetailDeliveryFee, BigDecimal> entry : retailDeliveryFees.entrySet()) {
                if (entry.getValue().signum() == 0) continue;
                OrderTotal fee = new OrderTotal();
                fee.setModule("retail-delivery-fee");
                fee.setOrderTotalType(OrderTotalType.PRODUCT);
                fee.setTitle(entry.getKey().orderTotalCode());
                fee.setOrderTotalCode(entry.getKey().orderTotalCode());
                fee.setSortOrder(taxCount++);
                fee.setValue(entry.getValue());
                orderTotals.add(fee);
                grandTotal = grandTotal.add(entry.getValue());
            }
            totalSortOrder = Math.max(totalSortOrder, taxCount);
            try {
                com.salesmanager.core.business.services.tax.taxamo.Invoice currencyDetails =
                        taxService.currencyConversion(store, country, zone, grandTotal);
                if (currencyDetails != null) {
                    totalSummary.setTotalLocal(currencyDetails.amount);
                    totalSummary.setCurrency(currencyDetails.currency_code);
                    if ("HR".equals(country) && "EUR".equals(currencyDetails.currency_code)
                            && EInvoiceRouting.businessNamed(customer.getBilling())
                            && customer.getBilling().getBuyerType() != InvoiceBuyerType.PUBLIC_AUTHORITY) {
                        quoteCroatiaInvoice(totalSummary, store, customer, vtxTaxCalc, grandTotal);
                    }
                }
            } catch (ServiceException | RuntimeException e) {
                LOGGER.warn("Unable to calculate the indicative currency total", e);
            }
        }

        OrderTotal orderTotal = new OrderTotal();
        orderTotal.setModule(Constants.OT_TOTAL_MODULE_CODE);
        orderTotal.setOrderTotalType(OrderTotalType.TOTAL);
        orderTotal.setOrderTotalCode("order.total.total");
        orderTotal.setTitle(Constants.OT_TOTAL_MODULE_CODE);
        orderTotal.setSortOrder(totalSortOrder);
        orderTotal.setValue(grandTotal);
        orderTotals.add(orderTotal);

        totalSummary.setTotal(grandTotal);
        totalSummary.setTotals(orderTotals);
        totalSummary.setRestCalls(taxService.getRestCalls());
        if (customer != null && customer.getBilling() != null) {
            String vatResult = customer.getBilling().getIsVatValid();
            if ("true".equals(vatResult) || "false".equals(vatResult)) {
                totalSummary.setVatNumberValid(Boolean.valueOf(vatResult));
            }
        }
        return totalSummary;

    }


    private void quoteCroatiaInvoice(OrderTotalSummary summary, MerchantStore storefront, Customer customer,
                                      VtxTaxCalc calculation, BigDecimal total) throws ServiceException {
        if (storefront.getCurrency() == null || "EUR".equals(storefront.getCurrency().getCode())
                || summary.getTotalLocal() == null || total.signum() <= 0) return;
        var seller = taxService.checkoutInvoiceSeller(storefront);
        if (seller == null || seller.getCurrency() == null || !"EUR".equals(seller.getCurrency().getCode())) return;
        var draft = new Order();
        draft.setBilling(customer.getBilling());
        draft.setDelivery(customer.getDelivery());
        if (!"HR".equals(EInvoiceRouting.domesticCountry(draft, seller, calculation))) return;
        var settings = taxService.getTaxConfiguration(seller);
        if (settings == null || !(settings.isCroatiaCheckoutPreview() || settings.isCroatiaCheckoutSandbox())) return;

        var currency = InvoiceCurrency.converted("EUR", summary.getTotalLocal(), total);
        var source = BigDecimal.ZERO;
        var payable = BigDecimal.ZERO;
        for (var line : calculation.data.getlineItems()) {
            if (line.extendedPrice != null && line.extendedPrice.signum() == 0
                    && line.product != null && CroatiaCheckoutInvoice.SHIPPING.equals(line.product.productClass)) continue;
            var amounts = currency.croatianLine(line);
            source = source.add(amounts.sourceGross());
            payable = payable.add(amounts.net()).add(amounts.vat());
        }
        if (source.compareTo(total) != 0) return;
        summary.setInvoiceExchangeRate(currency.rate());
        summary.setTotalLocal(payable);
    }

    @Override
    public OrderTotalSummary caculateOrderTotal(final OrderSummary orderSummary, final Customer customer, final MerchantStore store, final Language language) throws ServiceException {
        Validate.notNull(orderSummary,"Order summary cannot be null");
        Validate.notNull(orderSummary.getProducts(),"Order summary.products cannot be null");
        Validate.notNull(store,"MerchantStore cannot be null");
        Validate.notNull(customer,"Customer cannot be null");

        try {
            return caculateOrder(orderSummary, customer, store, language);
        } catch (ServiceException e) {
            throw e;
        } catch (Exception e) {
            throw new ServiceException(e);
        }

    }



    @Override
    public OrderTotalSummary caculateOrderTotal(final OrderSummary orderSummary, final MerchantStore store, final Language language) throws ServiceException {
        Validate.notNull(orderSummary,"Order summary cannot be null");
        Validate.notNull(orderSummary.getProducts(),"Order summary.products cannot be null");
        Validate.notNull(store,"MerchantStore cannot be null");

        try {
            return caculateOrder(orderSummary, null, store, language);
        } catch (Exception e) {
            throw new ServiceException(e);
        }

    }

    private OrderTotalSummary caculateShoppingCart( ShoppingCart shoppingCart, final Customer customer, final MerchantStore store, final Language language) throws Exception {


    	OrderSummary orderSummary = new OrderSummary();
    	orderSummary.setOrderSummaryType(OrderSummaryType.SHOPPINGCART);

    	if(!StringUtils.isBlank(shoppingCart.getPromoCode())) {
    		Date promoDateAdded = shoppingCart.getPromoAdded();//promo valid 1 day
    		if(promoDateAdded == null) {
    			promoDateAdded = new Date();
    		}
    		Instant instant = promoDateAdded.toInstant();
    		ZonedDateTime zdt = instant.atZone(ZoneId.systemDefault());
    		LocalDate date = zdt.toLocalDate();
    		//date added < date + 1 day
    		LocalDate tomorrow = LocalDate.now().plusDays(1);
    		if(date.isBefore(tomorrow)) {
    			orderSummary.setPromoCode(shoppingCart.getPromoCode());
    		} else {
    			//clear promo
    			shoppingCart.setPromoCode(null);
    			shoppingCartService.saveOrUpdate(shoppingCart);
    		}
    	}

    	List<ShoppingCartItem> itemList = new ArrayList<ShoppingCartItem>(shoppingCart.getLineItems());
    	//filter out unavailable
    	itemList = itemList.stream().filter(p -> p.getProduct().isAvailable()).collect(Collectors.toList());
    	orderSummary.setProducts(itemList);


    	return caculateOrder(orderSummary, customer, store, language);

    }


    /**
     * <p>Method will be used to calculate Shopping cart total as well will update price for each
     * line items.
     * </p>
     * @param shoppingCart Shopping cart
     * @param customer customer
     * @param store store
     * @param language language
     * @return {@link OrderTotalSummary}
     * @throws ServiceException Service Exception
     *
     */
    @Override
    public OrderTotalSummary calculateShoppingCartTotal(
                                                        final ShoppingCart shoppingCart, final Customer customer, final MerchantStore store,
                                                        final Language language) throws ServiceException {
        Validate.notNull(shoppingCart,"Order summary cannot be null");
        Validate.notNull(customer,"Customery cannot be null");
        Validate.notNull(store,"MerchantStore cannot be null.");
        try {
            return caculateShoppingCart(shoppingCart, customer, store, language);
        } catch (Exception e) {
            LOGGER.error( "Error while calculating shopping cart total" +e );
            throw new ServiceException(e);
        }

    }




    /**
     * <p>Method will be used to calculate Shopping cart total as well will update price for each
     * line items.
     * </p>
     * @param shoppingCart
     * @param store
     * @param language
     * @return {@link OrderTotalSummary}
     * @throws ServiceException
     *
     */
    @Override
    public OrderTotalSummary calculateShoppingCartTotal(
                                                        final ShoppingCart shoppingCart, final MerchantStore store, final Language language)
                                                                        throws ServiceException {
        Validate.notNull(shoppingCart,"Order summary cannot be null");
        Validate.notNull(store,"MerchantStore cannot be null");

        try {
            return caculateShoppingCart(shoppingCart, null, store, language);
        } catch (Exception e) {
            LOGGER.error( "Error while calculating shopping cart total" +e );
            throw new ServiceException(e);
        }
    }

    @Override
    public void delete(final Order order) throws ServiceException {


        super.delete(order);
    }


    @Override
    public ByteArrayOutputStream generateInvoice(final MerchantStore store, final Order order, final Language language) throws ServiceException {

        Validate.notNull(order.getOrderProducts(),"Order products cannot be null");
        Validate.notNull(order.getOrderTotal(),"Order totals cannot be null");

        try {
            return invoiceModule.createInvoice(store, order, language);
        } catch(Exception e) {
            throw new ServiceException(e);
        }



    }

    @Override
    public Order getOrder(final Long orderId, MerchantStore store ) {
    	Validate.notNull(orderId, "Order id cannot be null");
    	Validate.notNull(store, "Store cannot be null");
        return orderRepository.findOne(orderId, store.getId());
    }


    /** legacy **/
    @Override
    public OrderList listByStore(final MerchantStore store, final OrderCriteria criteria) {
        return orderRepository.listByStore(store, criteria);
    }

    @Override
    public OrderList getOrders(final OrderCriteria criteria, MerchantStore store) {
        return orderRepository.listOrders(store, criteria);
    }


    @Override
    public void saveOrUpdate(final Order order) throws ServiceException {

        if(order.getId()!=null && order.getId()>0) {
            LOGGER.debug("Updating Order");
            super.update(order);

        } else {
            LOGGER.debug("Creating Order");
            super.create(order);

        }
    }

	@Override
	public boolean hasDownloadFiles(Order order) throws ServiceException {

		Validate.notNull(order,"Order cannot be null");
		Validate.notNull(order.getOrderProducts(),"Order products cannot be null");
		Validate.notEmpty(order.getOrderProducts(),"Order products cannot be empty");

		boolean hasDownloads = false;
		for(OrderProduct orderProduct : order.getOrderProducts()) {

			if(CollectionUtils.isNotEmpty(orderProduct.getDownloads())) {
				hasDownloads = true;
				break;
			}
		}

		return hasDownloads;
	}

	@Override
	public List<Order> getCapturableOrders(MerchantStore store, Date startDate, Date endDate) throws ServiceException {

		List<Transaction> transactions = transactionService.listTransactions(startDate, endDate);

		List<Order> returnOrders = null;

		if(!CollectionUtils.isEmpty(transactions)) {

			returnOrders = new ArrayList<Order>();

			//order id
			Map<Long,Order> preAuthOrders = new HashMap<Long,Order> ();
			//order id
			Map<Long,List<Transaction>> processingTransactions = new HashMap<Long,List<Transaction>> ();

			for(Transaction trx : transactions) {
				Order order = trx.getOrder();
				if(TransactionType.AUTHORIZE.name().equals(trx.getTransactionType().name())) {
					preAuthOrders.put(order.getId(), order);
				}

				//put transaction
				List<Transaction> listTransactions = null;
				if(processingTransactions.containsKey(order.getId())) {
					listTransactions = processingTransactions.get(order.getId());
				} else {
					listTransactions = new ArrayList<Transaction>();
					processingTransactions.put(order.getId(), listTransactions);
				}
				listTransactions.add(trx);
			}

			//should have when captured
			/**
			 * Order id  Transaction type
			 * 1          AUTHORIZE
			 * 1          CAPTURE
			 */

			//should have when not captured
			/**
			 * Order id  Transaction type
			 * 2          AUTHORIZE
			 */

			for(Long orderId : processingTransactions.keySet()) {

				List<Transaction> trx = processingTransactions.get(orderId);
				if(CollectionUtils.isNotEmpty(trx)) {

					boolean capturable = true;
					for(Transaction t : trx) {

						if(TransactionType.CAPTURE.name().equals(t.getTransactionType().name())) {
							capturable = false;
						} else if(TransactionType.AUTHORIZECAPTURE.name().equals(t.getTransactionType().name())) {
							capturable = false;
						} else if(TransactionType.REFUND.name().equals(t.getTransactionType().name())) {
							capturable = false;
						}

					}

					if(capturable) {
						Order o = preAuthOrders.get(orderId);
						returnOrders.add(o);
					}

				}


			}
		}

		return returnOrders;
	}

    public String createInvoice(Order order, Customer customer, ArrayList<LineItem> items, MerchantStore store){
        return createInvoice(order, customer, items, store, null);
    }

    String createInvoice(Order order, Customer customer, ArrayList<LineItem> items, MerchantStore store,
                         LocalDate invoiceDate) {
        TransactionRequest trans =new TransactionRequest();
        trans.setForce_country_code(order.getBilling().getCountry().getIsoCode());
        trans.setBuyer_name(order.getBilling().getFirstName()+" "+order.getBilling().getLastName());
        trans.setBuyer_email(order.getCustomerEmailAddress());
        trans.setStatus("C");
        trans.setCustom_id(order.getId().toString());
        trans.setInvoice_number(order.getId().toString());
        if (invoiceDate != null) {
            trans.setInvoice_date(invoiceDate.toString());
        }
        trans.setCurrency_code(order.getCurrency().getCode());

        String vatNumber = order.getBilling().getVatNumber();
        trans.setBuyer_tax_number(StringUtils.isBlank(order.getBilling().getCompany()) || isMissingVatNumber(vatNumber)
                ? "n/a" : vatNumber);



     //   if(order.getBilling().getVatNumber() != null) {
    //      trans.setBuyer_tax_number(order.getBilling().getVatNumber());//DJR - Fixed
     //   }else {
     //       trans.setBuyer_tax_number("n/a");//DJR - Fixed logic
     //   }

        trans.setBuyer_ip(order.getIpAddress());

        Invoice_address invAddress =new Invoice_address();
        invAddress.setCountry(order.getBilling().getCountry().getIsoCode());
        invAddress.setCity(order.getBilling().getCity());
        invAddress.setPostal_code(order.getBilling().getPostalCode());
        invAddress.setFreeform_address(order.getBilling().getAddress()+" "+ order.getBilling().getCity() + " " + order.getBilling().getPostalCode()+ " " + order.getBilling().getCountry().getIsoCode());
        if((invAddress.getCountry().equals("US")) || (invAddress.getCountry().equals("CA")))
        {
            invAddress.setRegion(billingRegion(order.getBilling()));
        }
        trans.setInvoice_address(invAddress);
        //Setting Billing Country Code
        trans.setBilling_country_code(order.getBilling().getCountry().getIsoCode());

        ArrayList<Transaction_line> transaction_lines= new  ArrayList<Transaction_line>();
        Integer cont=0;
        for (LineItem itemProduct :items) {
            Transaction_line tLine= new Transaction_line();
            cont++;
            tLine.setDescription(itemProduct.product.productClass+"("+itemProduct.product.value+")");
            tLine.setQuantity( itemProduct.quantity.value);
            tLine.setAmount(itemProduct.extendedPrice);
            double taxRate = 0;
            if (itemProduct.extendedPrice.signum() != 0) {
                double taxAmount = CollectionUtils.emptyIfNull(itemProduct.getTaxes()).stream()
                        .mapToDouble(VtxTaxItem::getTaxAmount)
                        .sum();
                taxRate = taxAmount / itemProduct.extendedPrice.doubleValue() * 100;
            }
            tLine.setTax_rate(taxRate);
            tLine.setInformative("true");//TODO
            tLine.setCustom_id(cont.toString());//TODO
            transaction_lines.add(tLine);
        }
        trans.transaction_lines=transaction_lines;

        try {
            TaxConfiguration configuration = taxService.getTaxConfiguration(store);
            return new TaxamoClient(configuration).createInvoice(trans);
        } catch (TaxamoClient.Failure e) {
            throw new IllegalStateException("Taxamo invoice request failed for order " + order.getId() + ". "
                    + e.getMessage(), e);
        } catch (ServiceException e) {
            throw new IllegalStateException("Unable to load Taxamo configuration for order " + order.getId(), e);
        }
    }


    static Marshaller createInvoiceMarshaller() throws JAXBException {
        JAXBContext context = JAXBContext.newInstance(InvoiceType.class, UBLExtensionsType.class,
                InvoiceExtensionType.class, PaymentTermsExtensionType.class, DocumentReferenceExtensionType.class,
                com.salesmanager.core.business.services.tax.ecosio.vrbl.vertexinc.vrbl.extensioncomponent._1.PriceExtensionType.class);
        Marshaller marshaller = context.createMarshaller();
        marshaller.setProperty(Marshaller.JAXB_FORMATTED_OUTPUT, true);
        marshaller.setProperty("org.glassfish.jaxb.namespacePrefixMapper", new DefaultNamespacePrefixMapper());
        return marshaller;
    }

    private static String getHardcodedValue(String country, String type) {
       return HardcodedValueFetcher.getHardcodedValue(country,type);

    }
    private static boolean isMissingVatNumber(String vatNumber) {
        return StringUtils.isBlank(vatNumber) || "n/a".equalsIgnoreCase(vatNumber.trim());
    }

    private static String billingRegion(Billing billing) {
        return StringUtils.trimToNull(billing.getZone() == null ? billing.getState() : billing.getZone().getCode());
    }

    private static ProductDescription invoiceProductDescription(Product product, Language language) {
        if (language == null || StringUtils.isBlank(language.getCode())) return null;
        return CollectionUtils.emptyIfNull(product.getDescriptions()).stream()
                .filter(description -> description.getLanguage() != null && language.getCode().equals(description.getLanguage().getCode()))
                .findFirst().orElse(null);
    }

    private String invoiceProductText(String sku, MerchantStore store, Language preferredLanguage) {
        Product product = productService.getByCode(sku, store);
        if (product == null) return "";
        var description = invoiceProductDescription(product, preferredLanguage);
        if (description == null || StringUtils.isBlank(description.getDescription())) {
            description = invoiceProductDescription(product, store.getDefaultLanguage());
        }
        return description == null ? "" : Jsoup.parse(StringUtils.defaultString(description.getDescription())).text();
    }

    private record InvoiceItem(String sku, String name, String description, boolean shipping, OrderProduct orderedProduct) { }

    private static Map<String, OrderProduct> orderProductsBySku(Order order) {
        Map<String, OrderProduct> products = new HashMap<>();
        for (OrderProduct product : CollectionUtils.emptyIfNull(order.getOrderProducts())) {
            String sku = StringUtils.trimToNull(product.getSku());
            if (sku != null) products.putIfAbsent(sku, product);
        }
        return products;
    }

    private record CheckoutProductAmounts(BigDecimal quantity, BigDecimal net) {
        CheckoutProductAmounts add(CheckoutProductAmounts other) {
            return new CheckoutProductAmounts(quantity.add(other.quantity),
                    net == null || other.net == null ? null : net.add(other.net));
        }
    }

    private static void validatePeppolCheckoutProducts(Order order, List<LineItem> taxLines) {
        Map<String, CheckoutProductAmounts> ordered = new HashMap<>();
        for (OrderProduct product : order.getOrderProducts()) {
            String sku = StringUtils.trimToNull(product.getSku());
            if (sku == null) throw new IllegalStateException("Peppol checkout requires a SKU for each ordered product.");
            BigDecimal quantity = BigDecimal.valueOf(product.getProductQuantity());
            BigDecimal unitPrice = product.getOneTimeCharge();
            BigDecimal net = unitPrice == null ? null : unitPrice.multiply(quantity).setScale(2, RoundingMode.HALF_UP);
            ordered.merge(sku, new CheckoutProductAmounts(quantity, net), CheckoutProductAmounts::add);
        }

        Map<String, CheckoutProductAmounts> committed = new HashMap<>();
        for (LineItem line : taxLines) {
            if (line.quantity == null || !(line.quantity.value > 0) || !Double.isFinite(line.quantity.value)
                    || line.extendedPrice == null || line.extendedPrice.signum() < 0) {
                throw new IllegalStateException("Peppol invoice lines require positive quantities and nonnegative net amounts.");
            }
            String sku = line.product == null ? null : StringUtils.trimToNull(line.product.value);
            if (!ordered.containsKey(sku)) {
                if (line.product != null && CroatiaCheckoutInvoice.SHIPPING.equals(line.product.productClass)) continue;
                throw new IllegalStateException("A Peppol tax line does not match a checkout product.");
            }
            committed.merge(sku, new CheckoutProductAmounts(BigDecimal.valueOf(line.quantity.value),
                    line.extendedPrice.setScale(2, RoundingMode.HALF_UP)), CheckoutProductAmounts::add);
        }

        for (var entry : ordered.entrySet()) {
            var expected = entry.getValue();
            var actual = committed.get(entry.getKey());
            if (actual == null || expected.quantity().compareTo(actual.quantity()) != 0
                    || (expected.net() != null && expected.net().compareTo(actual.net()) != 0)) {
                throw new IllegalStateException("Peppol tax quantities or prices do not reconcile to the checkout products.");
            }
        }
    }

    private InvoiceItem invoiceItem(LineItem line, Map<String, OrderProduct> orderProducts, Map<String, String> descriptions,
                                    MerchantStore productStore, Customer customer) {
        String sku = line.product == null ? null : StringUtils.trimToNull(line.product.value);
        String productClass = line.product == null ? null : line.product.productClass;
        OrderProduct product = orderProducts.get(sku);
        boolean shipping = product == null && CroatiaCheckoutInvoice.SHIPPING.equals(productClass);
        String name = product == null ? productClass : StringUtils.defaultIfBlank(product.getProductName(), productClass);
        name = StringUtils.defaultIfBlank(name, StringUtils.defaultIfBlank(sku, "Item"));
        String description = product == null ? "" : descriptions.computeIfAbsent(sku,
                code -> invoiceProductText(product.getSku(), productStore, customer.getDefaultLanguage()));
        return new InvoiceItem(shipping ? null : sku, name, StringUtils.defaultIfBlank(description, name), shipping, product);
    }

    private static boolean croatiaBusinessOrder(Order order, MerchantStore store) {
        return EInvoiceRouting.businessNamed(order.getBilling())
                && order.getBilling().getBuyerType() != InvoiceBuyerType.PUBLIC_AUTHORITY
                && "HR".equals(EInvoiceRouting.countryCode(order.getBilling().getCountry()))
                && "HR".equals(EInvoiceRouting.countryCode(store.getCountry()));
    }

    private SandboxInvoiceReference submitCroatiaOrder(Order order, Customer customer, VtxTaxCalc tax, MerchantStore store,
                                                       TaxConfiguration configuration) {
        if (!"HR".equals(EInvoiceRouting.domesticCountry(order, store, tax)) || order.getCurrency() == null
                || !"EUR".equals(InvoiceCurrency.code(order, store)) || order.getId() == null) return null;
        try {
            var lines = croatiaCheckoutLines(order, customer, tax, store, configuration);
            VertexFranceSandbox.Submission receipt;
            if (configuration.isCroatiaCheckoutPreview()) {
                byte[] xml = franceSandbox.renderCroatiaCheckout(store, order.getBilling().getVatNumber(), order.getId(), lines, order.getPaymentType());
                saveVrblDraft(order, xml);
                if (!configuration.isCroatiaCheckoutSandbox()) return null;
                receipt = franceSandbox.submitCheckoutVrbl(Route.CROATIA_B2B, xml, store.getId());
            } else {
                receipt = franceSandbox.submitCroatiaCheckout(store, order.getBilling().getVatNumber(), order.getId(), lines, order.getPaymentType());
            }
            order.setEInvoiceRestCall(receipt.restCall());
            return new SandboxInvoiceReference(Route.CROATIA_B2B, receipt.messageId());
        } catch (IOException | IllegalArgumentException e) {
            recordInvoiceFailure(order, configuration.isCroatiaCheckoutSandbox());
            LOGGER.warn("Croatia checkout VRBL unavailable for order {}: {}", order.getId(), e.getMessage());
            return null;
        }
    }

    private VertexFranceSandbox.Submission submitMexicoOrder(Order order, Customer customer, VtxTaxCalc tax,
            MerchantStore store, TaxConfiguration configuration) {
        if (!"MX".equals(EInvoiceRouting.domesticCountry(order, store, tax)) || order.getCurrency() == null
                || !"MXN".equals(InvoiceCurrency.code(order, store)) || order.getId() == null || order.getDatePurchased() == null
                || order.getPaymentType() != PaymentType.MONEYORDER || !EInvoiceRouting.businessNamed(order.getBilling())
                || !MexicoCheckoutInvoice.validRfc(order.getBilling().getVatNumber())) return null;
        try {
            var currency = InvoiceCurrency.resolve(order, store, taxService);
            BigDecimal originalTotal = BigDecimal.ZERO;
            BigDecimal invoiceTotal = BigDecimal.ZERO;
            var codes = order.getInvoiceLineCodes() == null ? null :
                    InvoiceLineCodes.read(order.getInvoiceLineCodes(), InvoiceClassificationRule.MX);
            var classifications = codes == null ? MexicoCheckoutInvoice.classifications(configuration.getMexicoCheckoutSat()) : null;
            var products = orderProductsBySku(order);
            Map<String, String> descriptions = new HashMap<>();
            Map<String, BigDecimal> remaining = new HashMap<>();
            for (var product : order.getOrderProducts()) {
                if (StringUtils.isBlank(product.getSku())) {
                    throw new IllegalArgumentException("The Mexico checkout requires a catalog SKU for each ordered product.");
                }
                remaining.merge(product.getSku().strip(), BigDecimal.valueOf(product.getProductQuantity()), BigDecimal::add);
            }
            List<MexicoCheckoutInvoice.Line> lines = new ArrayList<>();
            for (var taxLine : tax.data.getlineItems()) {
                var item = invoiceItem(taxLine, products, descriptions, order.getMerchant(), customer);
                if (item.shipping() && taxLine.extendedPrice != null && taxLine.extendedPrice.signum() == 0) continue;
                var key = item.shipping() ? "SHIPPING" : item.sku();
                var mapped = codes == null ? null : codes.line(key);
                var classification = mapped == null ? classifications.get(key)
                        : new MexicoCheckoutInvoice.Classification(mapped.code(), mapped.unit());
                var taxes = CollectionUtils.emptyIfNull(taxLine.getTaxes());
                if (classification == null || (item.orderedProduct() == null && !item.shipping())
                        || taxes.size() != 1 || taxLine.quantity == null || taxLine.quantity.value <= 0
                        || taxLine.extendedPrice == null) {
                    throw new IllegalArgumentException("Each Mexico checkout product or delivery line needs a SAT classification, quantity, amount and IVA.");
                }
                var iva = taxes.iterator().next();
                BigDecimal net = taxLine.extendedPrice.setScale(2, RoundingMode.HALF_UP);
                if (!"VAT".equalsIgnoreCase(iva.taxType) && !"IVA".equalsIgnoreCase(iva.taxType)
                        || BigDecimal.valueOf(iva.taxable).setScale(2, RoundingMode.HALF_UP).compareTo(net) != 0) {
                    throw new IllegalArgumentException("Mexico CFDI checkout requires a matching committed IVA taxable amount.");
                }
                BigDecimal quantity = BigDecimal.valueOf(taxLine.quantity.value).stripTrailingZeros();
                if (!item.shipping()) remaining.merge(item.sku(), quantity.negate(), BigDecimal::add);
                BigDecimal rate = BigDecimal.valueOf(iva.getNominalRate()).movePointRight(2);
                BigDecimal vat = BigDecimal.valueOf(iva.getTaxAmount()).setScale(2, RoundingMode.HALF_UP);
                if (currency.vat(net, rate).compareTo(vat) != 0) {
                    throw new IllegalArgumentException("Mexico checkout IVA does not reconcile.");
                }
                originalTotal = originalTotal.add(net).add(vat);
                BigDecimal invoiceNet = currency.amount(net);
                BigDecimal invoiceVat = currency.vat(invoiceNet, rate);
                invoiceTotal = invoiceTotal.add(invoiceNet).add(invoiceVat);
                lines.add(new MexicoCheckoutInvoice.Line(item.sku(), item.name(), item.description(), classification,
                        quantity, invoiceNet, rate, invoiceVat));
            }
            if (remaining.values().stream().anyMatch(quantity -> quantity.signum() != 0)) {
                throw new IllegalArgumentException("The Mexico CFDI quantities do not reconcile to the ordered products.");
            }
            if (order.getTotal() == null || originalTotal.compareTo(order.getTotal()) != 0) {
                throw new IllegalArgumentException("Mexico checkout total does not reconcile.");
            }
            if (configuration.isMexicoCheckoutPreview()) {
                byte[] xml = franceSandbox.renderMexicoCheckout(store, order.getBilling(), order.getId(),
                        order.getDatePurchased().toInstant(), lines, invoiceTotal, configuration);
                saveVrblDraft(order, xml);
                return configuration.isMexicoCheckoutSandbox() ? franceSandbox.submitCheckoutVrbl(MexicoCheckoutInvoice.route(order.getBilling().getBuyerType()),
                        xml, store.getId(), configuration) : null;
            }
            return franceSandbox.submitMexicoCheckout(store, order.getBilling(), order.getId(),
                    order.getDatePurchased().toInstant(), lines, invoiceTotal, configuration);
        } catch (IOException | IllegalArgumentException e) {
            recordInvoiceFailure(order, configuration.isMexicoCheckoutSandbox());
            LOGGER.warn("Mexico CFDI checkout invoice unavailable for order {}: {}", order.getId(), e.getMessage());
            return null;
        }
    }

    private void saveVrblDraft(Order order, byte[] xml) throws IOException {
        CheckoutVrblDraft.save(order, xml);
        appendInvoiceHistory(order, CheckoutInvoiceOutcome.DRAFT_SAVED.name(), "Electronic invoice draft saved locally.");
    }

    private List<CroatiaCheckoutInvoice.Line> croatiaCheckoutLines(Order order, Customer customer, VtxTaxCalc calculation,
                                                                  MerchantStore store, TaxConfiguration configuration) {
        var currency = InvoiceCurrency.resolve(order, store, taxService);
        var codes = order.getInvoiceLineCodes() == null ? null :
                InvoiceLineCodes.read(order.getInvoiceLineCodes(), InvoiceClassificationRule.HR);
        var classifications = codes == null ? CroatiaCheckoutInvoice.classifications(configuration.getCroatiaCheckoutKpd()) : null;
        var products = orderProductsBySku(order);
        Map<String, Integer> remaining = new HashMap<>();
        for (var product : order.getOrderProducts()) {
            remaining.merge(StringUtils.trimToNull(product.getSku()), product.getProductQuantity(), Integer::sum);
        }
        Map<String, String> descriptions = new HashMap<>();
        List<CroatiaCheckoutInvoice.Line> lines = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO;
        for (var line : calculation.data.getlineItems()) {
            var item = invoiceItem(line, products, descriptions, order.getMerchant(), customer);
            if (line.extendedPrice == null) throw new IllegalArgumentException("A Croatia checkout line is missing its net amount.");
            if (item.shipping() && line.extendedPrice.signum() == 0) continue;
            if (item.orderedProduct() == null && !item.shipping()) {
                throw new IllegalArgumentException("A tax line does not match a Croatia checkout product.");
            }
            var key = item.shipping() ? CroatiaCheckoutInvoice.SHIPPING : item.sku();
            var mapped = codes == null ? null : codes.line(key);
            String classification = mapped == null ? classifications.get(key) : mapped.code();
            if (classification == null) throw new IllegalArgumentException("A Croatia checkout line is missing a KPD code.");
            if (line.quantity == null || line.quantity.value <= 0) {
                throw new IllegalArgumentException("The Croatia checkout sandbox requires positive quantities.");
            }
            var quantity = BigDecimal.valueOf(line.quantity.value).stripTrailingZeros();
            if (!item.shipping()) {
                if (quantity.scale() > 0 || quantity.compareTo(BigDecimal.valueOf(Integer.MAX_VALUE)) > 0) {
                    throw new IllegalArgumentException("The Croatia checkout quantity does not match the ordered item count.");
                }
                remaining.merge(item.sku(), -quantity.intValue(), Integer::sum);
            }
            var amounts = currency.croatianLine(line);
            total = total.add(amounts.sourceGross());
            var invoiceNet = amounts.net();
            var unitPrice = invoiceNet.divide(quantity, 6, RoundingMode.HALF_UP).stripTrailingZeros();
            lines.add(new CroatiaCheckoutInvoice.Line(item.sku(), item.name(), item.description(), classification, quantity,
                    StringUtils.defaultIfBlank(mapped == null ? null : mapped.unit(),
                            StringUtils.defaultIfBlank(line.quantity.unitOfMeasure, "C62")), unitPrice, invoiceNet, amounts.percent(), amounts.vat()));
        }
        if (lines.isEmpty() || remaining.values().stream().anyMatch(quantity -> quantity != 0)
                || order.getTotal() == null || total.compareTo(order.getTotal()) != 0) {
            throw new IllegalArgumentException("The Croatia sandbox invoice does not reconcile to the checkout quantities and total.");
        }
        return lines;
    }

    public String createElectronicInvoice(Order order, Customer customer, VtxTaxCalc vertexResponse, MerchantStore store, String TaxamoUrlInvoice)  {
        return createElectronicInvoice(order, customer, vertexResponse, store, TaxamoUrlInvoice,
                BelgiumInvoice.handles(order) ? Path.of("belgium-invoice-preview")
                        : GermanyInvoice.handles(order) ? Path.of("germany-invoice-preview") : null);
    }

    String createElectronicInvoice(Order order, Customer customer, VtxTaxCalc vertexResponse, MerchantStore store,
            String TaxamoUrlInvoice, Path outputDirectory) {
        try {
            if (order.invoiceSeller() != null) store = order.invoiceSeller();
            TaxConfiguration configuration = taxService.getTaxConfiguration(store);
            if (CountryProfileInvoice.supports(EInvoiceRouting.countryCode(store.getCountry()))) {
                return null; // Only the committed checkout path may submit a profile invoice.
            }
            if (croatiaBusinessOrder(order, store)) return null;
            if (PeppolCheckoutInvoice.handles(order, store, configuration)) {
                return createPeppolCheckoutInvoice(order, customer, vertexResponse, store, TaxamoUrlInvoice,
                        outputDirectory, configuration, false);
            }
            if (SlovakiaInvoice.handles(order, store, configuration)) {
                if (!SlovakiaInvoice.eligible(order, store, vertexResponse, configuration)) {
                    return null;
                }
                return createElectronicInvoice(order, customer, vertexResponse, store, TaxamoUrlInvoice,
                        outputDirectory == null ? SlovakiaInvoice.PREVIEW_DIRECTORY : outputDirectory,
                        configuration, false, SlovakiaInvoice.RECEIVER);
            }
            if (BelgiumInvoice.handles(order)) {
                if (!BelgiumInvoice.eligible(order, store, vertexResponse, configuration)) {
                    return null;
                }
                return createElectronicInvoice(order, customer, vertexResponse, store, TaxamoUrlInvoice,
                        outputDirectory, configuration, false, BelgiumInvoice.RECEIVER);
            }
            if (GermanyInvoice.handles(order)) {
                String receiver = GermanyInvoice.receiver(order, store, vertexResponse, configuration);
                if (receiver == null || !GermanyInvoice.supportsTax(vertexResponse)) {
                    return null;
                }
                return createElectronicInvoice(order, customer, vertexResponse, store, TaxamoUrlInvoice,
                        outputDirectory, configuration, false, receiver);
            }
            String invoiceCountry = EInvoiceRouting.configuredCountry(order, store, vertexResponse);
            if (invoiceCountry == null || "AU".equals(invoiceCountry) || "IE".equals(invoiceCountry) || "GR".equals(invoiceCountry)
                    || "RO".equals(invoiceCountry) || "RS".equals(invoiceCountry) || "DK".equals(invoiceCountry) || "IS".equals(invoiceCountry)
                    || "SK".equals(invoiceCountry) || "JP".equals(invoiceCountry) || "AE".equals(invoiceCountry)) {
                return null;
            }
            boolean franceB2b = EInvoiceRouting.franceB2bPreview(order, invoiceCountry, configuration);
            if ("FR".equals(invoiceCountry) && !franceB2b
                    && (EInvoiceRouting.domesticFranceBusiness(order, invoiceCountry)
                        || StringUtils.isBlank(getHardcodedValue("FR", "Sender")))) {
                return null;
            }
            return createElectronicInvoice(order, customer, vertexResponse, store, TaxamoUrlInvoice,
                    outputDirectory == null ? Path.of(".") : outputDirectory, configuration, franceB2b, null);
        } catch (ServiceException e) {
            throw new IllegalStateException("Vertex e-invoice configuration could not be read", e);
        }
    }

    private String createPeppolCheckoutInvoice(Order order, Customer customer, VtxTaxCalc tax, MerchantStore store,
            String invoiceUrl, Path outputDirectory, TaxConfiguration configuration, boolean submitSandbox) {
        var country = PeppolCheckoutInvoice.eligibleCountry(order, store, tax, configuration);
        if (country == null) return null;
        validatePeppolCheckoutProducts(order, tax.data.getlineItems());
        Route route = country.sandboxRoute;
        if (order.getBilling().getBuyerType() == InvoiceBuyerType.BUSINESS) {
            route = switch (country) {
                case DK -> Route.DENMARK_B2B;
                case IS -> Route.ICELAND_B2B;
                case JP -> Route.JAPAN_B2B;
                default -> route;
            };
        }
        if (order.getBilling().getBuyerType() == InvoiceBuyerType.PUBLIC_AUTHORITY) {
            route = switch (country) {
                case AE -> Route.UAE_B2G;
                case ES -> Route.SPAIN_B2G;
                default -> country.sandboxRoute;
            };
        }
        return createElectronicInvoice(order, customer, tax, store, invoiceUrl,
                outputDirectory == null ? PeppolCheckoutInvoice.previewDirectory(country) : outputDirectory,
                configuration, false, route == Route.SPAIN_B2G || route == Route.DENMARK_B2B || country == PeppolCheckoutInvoice.Country.AE
                        ? route.receiver() : country.receiver, submitSandbox ? route : null);
    }

    private String createElectronicInvoice(Order order, Customer customer, VtxTaxCalc vertexResponse, MerchantStore store,
            String TaxamoUrlInvoice, Path outputDirectory, TaxConfiguration configuration, boolean franceB2b,
            String peppolReceiver) {
        return createElectronicInvoice(order, customer, vertexResponse, store, TaxamoUrlInvoice, outputDirectory,
                configuration, franceB2b, peppolReceiver, null);
    }

    private String createCountryProfileInvoice(Order order, Customer customer, VtxTaxCalc tax, MerchantStore seller,
                                                TaxConfiguration settings) throws IOException {
        String country = EInvoiceRouting.domesticCountry(order, seller, tax);
        if (!CountryProfileInvoice.enabled(country, settings) || order.getBilling().getBuyerType() == null) return null;
        var route = CountryProfileInvoice.route(country, order.getBilling().getBuyerType() == InvoiceBuyerType.PUBLIC_AUTHORITY);
        if (route == null) return null;
        var xml = renderProfileInvoice(order, customer, tax, seller, settings, route, new HashMap<>(), null, false);
        if (settings.isPeppolCheckoutPreview()) saveVrblDraft(order, xml);
        if (!settings.isPeppolCheckoutSandbox()) return null;
        var receipt = franceSandbox.submitCountryProfile(route, xml, seller.getId(), settings);
        order.setEInvoiceRestCall(receipt.restCall());
        return receipt.reference(route).storedValue();
    }

    private byte[] renderProfileInvoice(Order order, Customer customer, VtxTaxCalc tax, MerchantStore seller,
                                        TaxConfiguration settings, Route route, Map<String, String> descriptions,
                                        DutchSandboxOptions dutchSample, boolean sample) {
        CountryProfileInvoice.validateSeller(route, seller, settings);
        CountryProfileInvoice.validateBuyer(route, order.getBilling());
        if (route == Route.GREECE_B2G && !GermanyInvoice.supportsTax(tax)) {
            throw new IllegalArgumentException("Greek goods invoices require one positive VAT rate per line.");
        }
        if ("RO".equals(route.country()) && !GermanyInvoice.supportsTax(tax)) {
            throw new IllegalArgumentException("Romanian checkout invoices require one positive VAT rate per line.");
        }
        if (route == Route.PORTUGAL_B2G && (!GermanyInvoice.supportsTax(tax)
                || tax.data.getlineItems().stream().anyMatch(line -> line.getTaxes().getFirst().getNominalRate() != 0.23))) {
            throw new IllegalArgumentException("Portuguese checkout invoices currently support the 23% VAT rate.");
        }
        var invoice = buildElectronicInvoice(order, customer, tax, seller, null, settings, false,
                null, descriptions, route);
        if (route == Route.PORTUGAL_B2G) {
            var extension = (InvoiceExtensionType) invoice.getUBLExtensions().getUBLExtension().getFirst()
                    .getExtensionContent().getAny();
            PortugalInvoice.apply(invoice, extension, order, sample);
        }
        if (route == Route.SERBIA_B2B) {
            if (!GermanyInvoice.supportsTax(tax) || tax.data.getlineItems().stream().anyMatch(line -> {
                double rate = line.getTaxes().getFirst().getNominalRate();
                return rate != 0.10 && rate != 0.20;
            })) {
                throw new IllegalArgumentException("Serbian commercial invoices require one VAT rate of 10% or 20% per line.");
            }
            var extension = (InvoiceExtensionType) invoice.getUBLExtensions().getUBLExtension().getFirst()
                    .getExtensionContent().getAny();
            SerbiaInvoice.apply(invoice, extension, order.getBilling(), sample ? "12345678"
                    : settings.getEinvoicingSandboxInputs().get(SerbiaInvoice.SELLER_REGISTRATION));
        }
        if ("IT".equals(route.country())) {
            if (!"EUR".equals(invoice.getDocumentCurrencyCode().getValue())) {
                throw new IllegalArgumentException("Italy FatturaPA checkout requires an EUR order.");
            }
            var supplier = invoice.getAccountingSupplierParty().getParty();
            var buyer = invoice.getAccountingCustomerParty().getParty();
            supplier.getPartyLegalEntity().getFirst().setCompanyID(null);
            buyer.getPartyLegalEntity().getFirst().setCompanyID(null);
            supplier.getPostalAddress().setCountrySubentity(null);
            supplier.getPostalAddress().getPostalZone().setValue(seller.getStorepostalcode().trim());
            buyer.getPostalAddress().setCountrySubentity(null);
            buyer.getPostalAddress().getPostalZone().setValue(order.getBilling().getPostalCode().trim());
            if (!CountryProfileInvoice.italyVat(order.getBilling().getVatNumber())) {
                buyer.getPartyTaxScheme().clear();
                var fiscalCode = new PartyIdentificationType();
                fiscalCode.setID(new IDType());
                fiscalCode.getID().setSchemeID("0210");
                fiscalCode.getID().setValue(CountryProfileInvoice.italyIdentifier(order.getBilling().getVatNumber()));
                buyer.getPartyIdentification().add(fiscalCode);
            }
            if (StringUtils.isBlank(order.getBilling().getBuyerReference())) invoice.setBuyerReference(null);
            var payment = invoice.getPaymentMeans().getFirst();
            payment.getPaymentMeansCode().setValue(CountryProfileInvoice.italyPaymentMeans(order.getPaymentType()));
            payment.getPaymentMeansCode().setName(null);
            payment.getPaymentID().clear();
            payment.setPayeeFinancialAccount(null);
            invoice.getPaymentTerms().getFirst().getNote().clear();
            invoice.getDelivery().clear();
        }
        if ("MY".equals(route.country())) {
            var buyer = order.getBilling();
            var supplierCode = new CountrySubentityCodeType();
            supplierCode.setValue(CountryProfileInvoice.malaysiaState(
                    seller.getZone(), seller.getStorestateprovince(), seller.getStorecity()));
            invoice.getAccountingSupplierParty().getParty().getPostalAddress().setCountrySubentityCode(supplierCode);
            var buyerCode = new CountrySubentityCodeType();
            buyerCode.setValue(CountryProfileInvoice.malaysiaState(buyer.getZone(), buyer.getState(), buyer.getCity()));
            invoice.getAccountingCustomerParty().getParty().getPostalAddress().setCountrySubentityCode(buyerCode);
            var shipTo = order.getDelivery();
            if (shipTo != null && shipTo.getCountry() != null) {
                var destination = new AddressType();
                destination.setStreetName(new StreetNameType());
                destination.getStreetName().setValue(shipTo.getAddress());
                destination.setCityName(new CityNameType());
                destination.getCityName().setValue(shipTo.getCity());
                destination.setPostalZone(new PostalZoneType());
                destination.getPostalZone().setValue(shipTo.getPostalCode());
                destination.setCountry(new CountryType());
                destination.getCountry().setIdentificationCode(new IdentificationCodeType());
                destination.getCountry().getIdentificationCode().setValue(shipTo.getCountry().getIsoCode());
                destination.setCountrySubentityCode(new CountrySubentityCodeType());
                destination.getCountrySubentityCode().setValue(CountryProfileInvoice.malaysiaDeliveryState(shipTo));
                invoice.getDelivery().getFirst().getDeliveryLocation().setAddress(destination);
            }
        }
        if (route == Route.NETHERLANDS_B2G) {
            if (dutchSample != null) {
                dutchSample.apply(invoice);
            } else {
                var payment = DutchCheckoutPayment.resolve(order.getPaymentType(), settings);
                payment.apply(invoice.getPaymentMeans().getFirst(), settings);
                String po = payment.purchaseOrder(order.getId());
                if (po == null) invoice.setOrderReference(null);
                else {
                    invoice.getOrderReference().getID().setValue(po);
                    invoice.getOrderReference().setSalesOrderID(null);
                }
            }
        }
        return marshalExample(invoice);
    }

    @Override
    public byte[] renderCountryProfileExample(MerchantStore store, TaxConfiguration settings, Route route) {
        var config = settings == null ? new TaxConfiguration() : settings;
        CountryProfileInvoice.validateSeller(route, store, config);
        String country = route.country();
        var buyer = new Billing();
        buyer.setCountry(store.getCountry());
        buyer.setCompany(route.authority() ? "Example public authority" : "Example business");
        if ("MY".equals(country)) {
            buyer.setZone(store.getZone());
            buyer.setState(store.getStorestateprovince());
        }
        buyer.setFirstName("Example");
        buyer.setLastName("Buyer");
        buyer.setAddress("2 Example Street");
        buyer.setCity(store.getStorecity());
        buyer.setPostalCode(store.getStorepostalcode());
        buyer.setTelephone(store.getStorephone());
        buyer.setBuyerType(route.authority() ? InvoiceBuyerType.PUBLIC_AUTHORITY : InvoiceBuyerType.BUSINESS);
        buyer.setBuyerReference(StringUtils.defaultIfBlank(HardcodedValueFetcher.sandboxValue(country, "BuyerReference", settings),
                "TEST-" + UUID.randomUUID().toString().substring(0, 8)));
        buyer.setVatNumber(HardcodedValueFetcher.sandboxValue(country, "AccountingCustomerPartyVAT", settings));
        buyer.setPeppolScheme(HardcodedValueFetcher.sandboxValue(country, "ReceiverEndpointIDSchemeID", settings));
        buyer.setPeppolEndpoint(HardcodedValueFetcher.sandboxValue(country, "ReceiverEndpointID", settings));
        if ("RO".equals(country)) {
            buyer.setState("RO-CT");
            buyer.setCity("Constanta");
            buyer.setPostalCode("900001");
            buyer.setVatNumber(route.authority() ? "87654329" : "RO12345674");
            RomaniaInvoice.useConfiguredExampleBuyer(route, config, buyer);
            buyer.setPeppolScheme(null);
            buyer.setPeppolEndpoint(null);
        }
        if (route == Route.PORTUGAL_B2G) {
            buyer.setVatNumber("PT987654322");
            buyer.setCity("Amadora");
            buyer.setPostalCode("2610-011");
            buyer.setPeppolScheme(null);
            buyer.setPeppolEndpoint(null);
            buyer.setBuyerReference("TEST-PT-AUTHORITY");
        }
        if (route == Route.GREECE_B2G) {
            buyer.setVatNumber("EL987654324");
            buyer.setPeppolScheme("9933");
            buyer.setPeppolEndpoint("987654324");
        }
        if (route == Route.SERBIA_B2B) {
            buyer.setVatNumber("RS987654328");
            buyer.setPeppolScheme(SerbiaInvoice.ENDPOINT_SCHEME);
            buyer.setPeppolEndpoint("987654328");
            buyer.setCompanyRegistrationNumber("87654321");
        }
        if ("IT".equals(country)) {
            buyer.setVatNumber(StringUtils.defaultIfBlank(HardcodedValueFetcher.sandboxValue(country, "BuyerFiscalCode", config),
                    buyer.getVatNumber()));
            buyer.setPeppolScheme(null);
            buyer.setPeppolEndpoint(CountryProfileInvoice.italySampleSdi(route, config));
        }
        return renderExample(store, config, buyer, route);
    }

    @Override
    public byte[] renderEstoniaVrblExample(MerchantStore store, TaxConfiguration settings) {
        var seller = new MerchantStore(null, store.getCode(), store.getStorename());
        seller.setCountry(store.getCountry());
        seller.setStoreaddress(StringUtils.defaultIfBlank(store.getStoreaddress(), "1 Example Street"));
        seller.setStorecity(StringUtils.defaultIfBlank(store.getStorecity(), "Tallinn"));
        seller.setStorepostalcode(StringUtils.defaultIfBlank(store.getStorepostalcode(), "10111"));
        seller.setStorephone(StringUtils.defaultIfBlank(store.getStorephone(), "+372 000 0000"));
        seller.setStoreEmailAddress(StringUtils.defaultIfBlank(store.getStoreEmailAddress(), "seller@example.test"));
        seller.setVatNumber(StringUtils.defaultIfBlank(store.getVatNumber(), "EE000000000"));

        var example = new TaxConfiguration();
        example.setPeppolCheckoutSender(StringUtils.defaultIfBlank(settings.getPeppolCheckoutSender(), "EXAMPLE-SENDER"));
        example.setPeppolCheckoutSellerScheme(StringUtils.defaultIfBlank(settings.getPeppolCheckoutSellerScheme(), "0191"));
        example.setPeppolCheckoutSellerEndpoint(StringUtils.defaultIfBlank(settings.getPeppolCheckoutSellerEndpoint(), "00000000"));
        example.setPeppolCheckoutPayeeIban(StringUtils.defaultIfBlank(settings.getPeppolCheckoutPayeeIban(), "EE000000000000000000"));

        var buyer = new Billing();
        buyer.setCountry(store.getCountry());
        buyer.setCompany("Example public authority");
        buyer.setFirstName("Example");
        buyer.setLastName("Buyer");
        buyer.setAddress("2 Example Street");
        buyer.setCity("Tartu");
        buyer.setPostalCode("51004");
        buyer.setTelephone("+372 000 0001");
        buyer.setBuyerType(InvoiceBuyerType.PUBLIC_AUTHORITY);
        buyer.setBuyerReference("EXAMPLE-PO-001");
        buyer.setPeppolScheme("0191");
        buyer.setPeppolEndpoint("00000001");
        return renderExample(seller, example, buyer, null);
    }

    private byte[] renderExample(MerchantStore seller, TaxConfiguration example, Billing buyer, Route profileRoute) {
        var customer = new Customer();
        customer.setBilling(buyer);

        var order = new Order();
        order.setId(profileRoute == null ? 1L : InvoiceMessageReference.exampleOrderId());
        order.setMerchant(seller);
        order.setBilling(buyer);
        order.setCustomerEmailAddress("buyer@example.test");
        order.setDatePurchased(new Date());
        var currency = new com.salesmanager.core.model.reference.currency.Currency();
        currency.setCurrency(java.util.Currency.getInstance("EUR"));
        order.setCurrency(profileRoute == null ? currency : seller.getCurrency());
        boolean dutchExample = profileRoute == Route.NETHERLANDS_B2G;
        if (profileRoute == Route.GREECE_B2G) GreeceInvoice.addSampleRegistration(order);
        if (profileRoute != null && "IT".equals(profileRoute.country())) order.setPaymentType(PaymentType.CREDITCARD);
        if (profileRoute == Route.PORTUGAL_B2G) order.setPaymentType(PaymentType.CREDITCARD);
        int sampleVat = profileRoute == Route.PORTUGAL_B2G ? 23 : profileRoute != null && "RO".equals(profileRoute.country()) ? 21 : profileRoute == Route.GREECE_B2G ? 24 : profileRoute == Route.SWEDEN_B2G ? 25 : dutchExample ? 21
                : profileRoute != null && "IT".equals(profileRoute.country()) ? 22 : 20;
        order.setTotal(BigDecimal.valueOf(100 + sampleVat).setScale(2));
        var product = new OrderProduct();
        product.setSku("EXAMPLE-ITEM");
        product.setProductName("Example order item");
        var sampleRule = profileRoute == null ? null :
                InvoiceClassificationRule.forRoute(profileRoute.country(), buyer.getBuyerType());
        if (sampleRule != null && sampleRule.retailExample() != null) {
            product.setProductName("Example soft drink");
            order.setInvoiceLineCodes(new InvoiceLineCodes(sampleRule,
                    Map.of(product.getSku(), sampleRule.retailExample())).snapshot());
        }
        product.setProductQuantity(1);
        product.setOneTimeCharge(new BigDecimal("100.00"));
        order.getOrderProducts().add(product);

        var tax = new VtxTaxItem();
        tax.nominalRate = sampleVat / 100.0;
        tax.taxable = 100.0;
        tax.calculatedTax = sampleVat;
        var line = new LineItem();
        line.product = new com.salesmanager.core.business.services.tax.vertex.Product();
        line.product.value = product.getSku();
        line.product.productClass = product.getProductName();
        line.quantity = new com.salesmanager.core.business.services.tax.vertex.Quantity();
        line.quantity.value = 1;
        line.extendedPrice = product.getOneTimeCharge();
        line.setTaxes(new ArrayList<>(List.of(tax)));
        var calculation = new VtxTaxCalc();
        calculation.data = new com.salesmanager.core.business.services.tax.vertex.VtxTaxCalcResp();
        calculation.data.getlineItems().add(line);

        var descriptions = new HashMap<>(Map.of(product.getSku(),
                order.getInvoiceLineCodes() == null ? "Synthetic test item" : "Example retail soft drink"));
        if (profileRoute != null) return renderProfileInvoice(order, customer, calculation, seller, example, profileRoute, descriptions,
                dutchExample ? DutchSandboxOptions.from(example.getEinvoicingSandboxInputs()) : null, true);
        return marshalExample(buildElectronicInvoice(order, customer, calculation, seller, null, example, false,
                Route.ESTONIA_B2G.receiver(), descriptions, null));
    }

    private byte[] marshalExample(InvoiceType invoice) {
        try {
            var xml = new ByteArrayOutputStream();
            createInvoiceMarshaller().marshal(new ObjectFactory().createInvoice(invoice), xml);
            return xml.toByteArray();
        } catch (JAXBException e) {
            throw new IllegalStateException("Could not render the VRBL invoice.", e);
        }
    }

    private static String previewKey(Order order, MerchantStore store) {
        return order.getBilling().getCountry().getIsoCode() + "-" + store.getCode() + "-" + order.getId();
    }

    private InvoiceType buildElectronicInvoice(Order order, Customer customer, VtxTaxCalc vertexResponse, MerchantStore store,
            String TaxamoUrlInvoice, TaxConfiguration configuration, boolean franceB2b,
            String peppolReceiver, Map<String, String> descriptionsBySku, Route profileRoute) {
        boolean peppolOrder = peppolReceiver != null;
        boolean belgium = BelgiumInvoice.RECEIVER.equals(peppolReceiver);
        boolean peppolCheckout = PeppolCheckoutInvoice.supportsReceiver(peppolReceiver);
        boolean japan = Route.JAPAN_B2B.receiver().equals(peppolReceiver);
        boolean preview = franceB2b || peppolOrder || profileRoute != null;
        boolean italy = profileRoute != null && "IT".equals(profileRoute.country());
        if (franceB2b && !GermanyInvoice.supportsTax(vertexResponse)) {
            throw new IllegalArgumentException("France goods checkout requires one positive VAT rate per line.");
        }
        com.salesmanager.core.business.services.tax.taxamo.Invoice currencyDetails;
        try {
            if (preview || InvoiceCurrency.routed(order, store)) {
                var currency = InvoiceCurrency.resolve(order, store, taxService);
                currencyDetails = new com.salesmanager.core.business.services.tax.taxamo.Invoice();
                currencyDetails.currency_code = currency.code();
                currencyDetails.amount = currency.rate();
            } else {
                currencyDetails = taxService.currencyConversion(store, order.getBilling().getCountry().getIsoCode(),
                        billingRegion(order.getBilling()), BigDecimal.ONE);
            }
        } catch (ServiceException e) {
            throw new IllegalStateException("Taxamo invoice currency conversion failed", e);
        }
        if (currencyDetails == null) {
            throw new IllegalStateException("Taxamo invoice currency conversion is unavailable for order " + order.getId());
        }

        String eInvCountry=order.getBilling().getCountry().getIsoCode();
        java.util.function.Function<String, String> invoiceSetting = franceB2b ? PeppolOrderInvoice::invoiceSetting
                : peppolOrder ? key -> Route.AUSTRALIA_B2G.receiver().equals(peppolReceiver) && "TaxSchemeID".equals(key)
                ? "GST" : PeppolOrderInvoice.invoiceSetting(key)
                : profileRoute != null ? key -> {
                    if (profileRoute == Route.SWEDEN_B2G
                            && StringUtils.isAllBlank(configuration.getPeppolCheckoutSellerScheme(), configuration.getPeppolCheckoutSellerEndpoint())) {
                        if ("SenderEndpointIDSchemeID".equals(key)) return "0007";
                        if ("SenderEndpointID".equals(key)) return store.getVatNumber().trim().substring(2, 12);
                    }
                    return CountryProfileInvoice.value(profileRoute, configuration, order.getBilling(), key);
                }
                : key -> getHardcodedValue(eInvCountry, key);
        int decimalScale = Integer.parseInt(invoiceSetting.apply("DecimalScale"));
        InvoiceType eInv =new InvoiceType();

        eInv.setUBLExtensions(new UBLExtensionsType());
        UBLExtensionsType uBLExtensionsType=new UBLExtensionsType();
        UBLExtensionType uBLExtension=new UBLExtensionType();
        ExtensionContentType extensionContentType=new ExtensionContentType();
        InvoiceExtensionType invoiceExtension=new InvoiceExtensionType();
        if (!invoiceSetting.apply("InstallationSerialNumber").isEmpty())
            invoiceExtension.setInstallationSerialNumber(invoiceSetting.apply("InstallationSerialNumber"));
        if (!invoiceSetting.apply("InvoiceSeries").isEmpty())
            invoiceExtension.setInvoiceSeries(invoiceSetting.apply("InvoiceSeries"));
        if (!invoiceSetting.apply("InvoiceSubtypeCode").isEmpty())
            invoiceExtension.setInvoiceSubtypeCode(invoiceSetting.apply("InvoiceSubtypeCode"));

        invoiceExtension.setRoutingDetails(new RoutingDetailsType());
        invoiceExtension.getRoutingDetails().setSender(italy ? CountryProfileInvoice.italyIdentifier(store.getVatNumber())
                : invoiceSetting.apply("Sender"));
        invoiceExtension.getRoutingDetails().setReceiver(invoiceSetting.apply("Receiver"));
        if (!invoiceSetting.apply("ReceiverEndpointIDSchemeID").isEmpty()) {
              invoiceExtension.getRoutingDetails().setReceiverDetails(invoiceSetting.apply("ReceiverEndpointIDSchemeID")+":"+invoiceSetting.apply("ReceiverEndpointID"));
        }
        if (!invoiceSetting.apply("SdIReceiverCode").isEmpty())
            invoiceExtension.setSdIReceiverCode((invoiceSetting.apply("SdIReceiverCode")));
        if (!invoiceSetting.apply("TransmissionFormatCode").isEmpty())
            invoiceExtension.setTransmissionFormatCode((invoiceSetting.apply("TransmissionFormatCode")));

        invoiceExtension.setProcessDetails(new ProcessDetailsType());
        invoiceExtension.getProcessDetails().setCompanyCode(store.getStorename());


       // invoiceExtension.setInvoiceSubtypeCode(invoiceSetting.apply("InvoiceSubtypeCode"));
        extensionContentType.setAny(invoiceExtension);

        uBLExtension.setExtensionContent(extensionContentType);

        eInv.getUBLExtensions().getUBLExtension().add(uBLExtension);
        eInv.setCustomizationID(new CustomizationIDType());
        eInv.getCustomizationID().setValue("urn:vertexinc:vrbl:billing:1");

        eInv.setProfileID(new ProfileIDType());
        eInv.getProfileID().setValue("urn:vertexinc:vrbl:billing:1");

        eInv.setUUID(new UUIDType());
        var buyerType = order.getBilling().getBuyerType();
        if (buyerType == null && (preview || EInvoiceRouting.businessNamed(order.getBilling()))) {
            buyerType = InvoiceBuyerType.BUSINESS;
        }
        String invoiceNumber = InvoiceMessageReference.checkout(eInvCountry, buyerType, order.getId());
        eInv.getUUID().setValue((preview ? UUID.nameUUIDFromBytes(previewKey(order, store).getBytes(StandardCharsets.UTF_8))
                : UUID.randomUUID()).toString());

        eInv.setIssueDate(new IssueDateType());
        eInv.setIssueTime(new IssueTimeType());
        eInv.setDueDate(new DueDateType());

        try {
            eInv.getIssueDate().setValue(DatatypeFactory.newInstance().newXMLGregorianCalendar(new SimpleDateFormat("yyyy-MM-dd").format(order.getDatePurchased())));
            eInv.getIssueTime().setValue(DatatypeFactory.newInstance().newXMLGregorianCalendar(new SimpleDateFormat("HH:mm:ss'Z'").format(order.getDatePurchased())));

            eInv.getDueDate().setValue(DatatypeFactory.newInstance().newXMLGregorianCalendar(new SimpleDateFormat("yyyy-MM-dd").format(order.getDatePurchased())));
        } catch (DatatypeConfigurationException e) {
                throw new RuntimeException(e);
        }

        eInv.setID(new IDType());
        eInv.getID().setValue(invoiceNumber);
        eInv.setInvoiceTypeCode(new InvoiceTypeCodeType());
        eInv.getInvoiceTypeCode().setValue(invoiceSetting.apply("InvoiceTypeCode"));
        eInv.setDocumentCurrencyCode(new DocumentCurrencyCodeType());
        eInv.getDocumentCurrencyCode().setValue(currencyDetails.currency_code);

        eInv.setBuyerReference(new BuyerReferenceType());
        eInv.getBuyerReference().setValue(invoiceSetting.apply("BuyerReference"));

        NoteType noteType=new NoteType();
        noteType.setValue("This is an invoice generated by the SE team using Shopizer");
        noteType.setLanguageID("en");
        eInv.getNote().add(noteType);

        if (!peppolOrder) {
            eInv.setOrderReference(new OrderReferenceType());
            eInv.getOrderReference().setID(new IDType());
            eInv.getOrderReference().getID().setValue(order.getId().toString());
            if (order.getCustomerId() != null) {
                eInv.getOrderReference().setSalesOrderID(new SalesOrderIDType());
                eInv.getOrderReference().getSalesOrderID().setValue(order.getCustomerId().toString());
            }
        }



        if (!invoiceSetting.apply("DocumentDescription1").isEmpty()){//Add greece MARK
            DocumentReferenceType documentReferenceType1=new DocumentReferenceType();
            documentReferenceType1.setID(new IDType());
            documentReferenceType1.getID().setValue(order.getId().toString());
            DocumentDescriptionType docDesc1=new DocumentDescriptionType();
            docDesc1.setValue(invoiceSetting.apply("DocumentDescription1"));
            documentReferenceType1.getDocumentDescription().add(docDesc1);
            eInv.getAdditionalDocumentReference().add(documentReferenceType1);
        }

        if (!preview) {
            attachTaxamoInvoicePdf(eInv, order.getId(), eInvCountry, TaxamoUrlInvoice);
        }

        eInv.setAccountingSupplierParty(new SupplierPartyType());
        eInv.getAccountingSupplierParty().setParty(new PartyType());


        PartyNameType partyName= new PartyNameType();
        partyName.setName(new NameType());
        NameType nameType=new NameType();
        nameType.setValue(profileRoute == null ? "Vertex Inc." : store.getStorename());
        partyName.setName(nameType);

        //AccountingSupplierParty
        eInv.getAccountingSupplierParty().getParty().getPartyName().add(partyName);

        if (!invoiceSetting.apply("SenderEndpointID").isEmpty()){
            eInv.getAccountingSupplierParty().getParty().setEndpointID(new EndpointIDType());
            eInv.getAccountingSupplierParty().getParty().getEndpointID().setValue(invoiceSetting.apply("SenderEndpointID"));
            eInv.getAccountingSupplierParty().getParty().getEndpointID().setSchemeID(invoiceSetting.apply("SenderEndpointIDSchemeID"));
        }

        eInv.getAccountingSupplierParty().getParty().setPostalAddress(new AddressType());
        eInv.getAccountingSupplierParty().getParty().getPostalAddress().setStreetName(new StreetNameType());
        eInv.getAccountingSupplierParty().getParty().getPostalAddress().getStreetName().setValue(store.getStoreaddress());

        if (!invoiceSetting.apply("BuildingNumber").isEmpty()) {
            eInv.getAccountingSupplierParty().getParty().getPostalAddress().setBuildingNumber(new BuildingNumberType());
            eInv.getAccountingSupplierParty().getParty().getPostalAddress().getBuildingNumber().setValue(invoiceSetting.apply("BuildingNumber"));//TODO: fix hardcoded
        }
        if (!invoiceSetting.apply("CitySubdivisionName").isEmpty()) {
            eInv.getAccountingSupplierParty().getParty().getPostalAddress().setCitySubdivisionName(new CitySubdivisionNameType());
            eInv.getAccountingSupplierParty().getParty().getPostalAddress().getCitySubdivisionName().setValue(invoiceSetting.apply("CitySubdivisionName"));//TODO: fix hardcoded
        }
        eInv.getAccountingSupplierParty().getParty().getPostalAddress().setCityName(new CityNameType());
        eInv.getAccountingSupplierParty().getParty().getPostalAddress().getCityName().setValue(store.getStorecity());
        eInv.getAccountingSupplierParty().getParty().getPostalAddress().setPostalZone(new PostalZoneType());
        eInv.getAccountingSupplierParty().getParty().getPostalAddress().getPostalZone().setValue(store.getStorepostalcode());

        eInv.getAccountingSupplierParty().getParty().getPostalAddress().setCountrySubentity(new CountrySubentityType());
        eInv.getAccountingSupplierParty().getParty().getPostalAddress().getCountrySubentity().setValue(invoiceSetting.apply("CountrySubentity"));//TODO: fix hardcoded

        eInv.getAccountingSupplierParty().getParty().getPostalAddress().setCountry(new CountryType());
        eInv.getAccountingSupplierParty().getParty().getPostalAddress().getCountry().setIdentificationCode(new IdentificationCodeType());
        eInv.getAccountingSupplierParty().getParty().getPostalAddress().getCountry().getIdentificationCode().setValue(store.getCountry().getIsoCode());//TODO: testing country

        if (!invoiceSetting.apply("IndustryClassificationCodeValue").isEmpty()) {
            eInv.getAccountingSupplierParty().getParty().setIndustryClassificationCode(new IndustryClassificationCodeType());
            eInv.getAccountingSupplierParty().getParty().getIndustryClassificationCode().setName(invoiceSetting.apply("IndustryClassificationCodeName"));
            eInv.getAccountingSupplierParty().getParty().getIndustryClassificationCode().setValue(invoiceSetting.apply("IndustryClassificationCodeValue"));
        }

        PartyTaxSchemeType partyScheme=new PartyTaxSchemeType();
        partyScheme.setRegistrationName(new RegistrationNameType());
        partyScheme.getRegistrationName().setValue(store.getStorename());
        partyScheme.setCompanyID(new CompanyIDType());
        String sellerVat = store.getCountry() != null && eInvCountry.equalsIgnoreCase(store.getCountry().getIsoCode())
                && StringUtils.isNotBlank(store.getVatNumber())
                ? store.getVatNumber().trim() : invoiceSetting.apply("AccountingSupplierPartyVAT");
        partyScheme.getCompanyID().setValue(italy ? CountryProfileInvoice.italyIdentifier(sellerVat) : sellerVat);
        if(!invoiceSetting.apply("CompanyIDSchemeID").isEmpty())
            partyScheme.getCompanyID().setSchemeID(invoiceSetting.apply("CompanyIDSchemeID"));

        if(!invoiceSetting.apply("TaxLevelCode").isEmpty()) {
            partyScheme.setTaxLevelCode(new TaxLevelCodeType());
            partyScheme.getTaxLevelCode().setValue(invoiceSetting.apply("TaxLevelCode"));
        }
        partyScheme.setTaxScheme(new TaxSchemeType());
        partyScheme.getTaxScheme().setID(new IDType());
        partyScheme.getTaxScheme().getID().setValue(invoiceSetting.apply("TaxSchemeID"));
        eInv.getAccountingSupplierParty().getParty().getPartyTaxScheme().add(partyScheme);

        PartyLegalEntityType partyLegalEntityType=new PartyLegalEntityType();
        partyLegalEntityType.setRegistrationName(new RegistrationNameType());
        partyLegalEntityType.getRegistrationName().setValue(store.getStorename());
        partyLegalEntityType.setCompanyID(new CompanyIDType());
        partyLegalEntityType.getCompanyID().setValue(sellerVat);
        if(!invoiceSetting.apply("CompanyIDSchemeID").isEmpty())
            partyLegalEntityType.getCompanyID().setSchemeID(invoiceSetting.apply("CompanyIDSchemeID"));
        eInv.getAccountingSupplierParty().getParty().getPartyLegalEntity().add(partyLegalEntityType);

        ContactType contact= new ContactType();
        contact.setID(new IDType());
        contact.getID().setValue(store.getCode());
        contact.setName(new NameType());
        contact.getName().setValue(store.getStorename());
        contact.setTelephone(new TelephoneType());
        contact.getTelephone().setValue(store.getStorephone());
        contact.setTelefax(new TelefaxType());
        contact.getTelefax().setValue(store.getStorephone());
        contact.setElectronicMail(new ElectronicMailType());
        contact.getElectronicMail().setValue(store.getStoreEmailAddress());

        //AccountingSupplierParty
        eInv.getAccountingSupplierParty().getParty().setContact(contact);

        eInv.setAccountingCustomerParty(new CustomerPartyType());
        eInv.getAccountingCustomerParty().setSupplierAssignedAccountID(new SupplierAssignedAccountIDType());
        eInv.getAccountingCustomerParty().getSupplierAssignedAccountID( ).setValue("VRTXSL02");
        eInv.getAccountingCustomerParty().setParty(new PartyType());
        PartyNameType partyNameAc= new PartyNameType();
        partyNameAc.setName(new NameType());
        partyNameAc.getName().setValue(profileRoute != null ? order.getBilling().getCompany()
                : customer.getBilling().getFirstName()+" "+customer.getBilling().getLastName());



        if (!invoiceSetting.apply("ReceiverEndpointID").isEmpty()) {
            eInv.getAccountingCustomerParty().getParty().setEndpointID(new EndpointIDType());
            eInv.getAccountingCustomerParty().getParty().getEndpointID().setValue(invoiceSetting.apply("ReceiverEndpointID"));
            eInv.getAccountingCustomerParty().getParty().getEndpointID().setSchemeID(invoiceSetting.apply("ReceiverEndpointIDSchemeID"));
        }
        eInv.getAccountingCustomerParty().getParty().getPartyName().add(partyNameAc);
        eInv.getAccountingCustomerParty().getParty().setPostalAddress(new AddressType());
        eInv.getAccountingCustomerParty().getParty().getPostalAddress().setStreetName(new StreetNameType());
        eInv.getAccountingCustomerParty().getParty().getPostalAddress().getStreetName().setValue(order.getBilling().getAddress());

        if (!invoiceSetting.apply("BuildingNumber").isEmpty()) {
            eInv.getAccountingCustomerParty().getParty().getPostalAddress().setBuildingNumber(new BuildingNumberType());
            eInv.getAccountingCustomerParty().getParty().getPostalAddress().getBuildingNumber().setValue(invoiceSetting.apply("BuildingNumber"));//TODO:fix hardcoded
        }
        if (!invoiceSetting.apply("CitySubdivisionName").isEmpty()) {
            eInv.getAccountingCustomerParty().getParty().getPostalAddress().setCitySubdivisionName(new CitySubdivisionNameType());
            eInv.getAccountingCustomerParty().getParty().getPostalAddress().getCitySubdivisionName().setValue(invoiceSetting.apply("CitySubdivisionName"));//TODO:fix hardcoded
        }
        eInv.getAccountingCustomerParty().getParty().getPostalAddress().setPostalZone(new PostalZoneType());
        eInv.getAccountingCustomerParty().getParty().getPostalAddress().getPostalZone().setValue(order.getBilling().getPostalCode());
        eInv.getAccountingCustomerParty().getParty().getPostalAddress().setCountrySubentity(new CountrySubentityType());
        eInv.getAccountingCustomerParty().getParty().getPostalAddress().getCountrySubentity().setValue(invoiceSetting.apply("CountrySubentity"));//TODO:fix hardcoded
        eInv.getAccountingCustomerParty().getParty().getPostalAddress().setCityName(new CityNameType());
        eInv.getAccountingCustomerParty().getParty().getPostalAddress().getCityName().setValue(order.getBilling().getCity());
        eInv.getAccountingCustomerParty().getParty().getPostalAddress().setCountry(new CountryType());
        eInv.getAccountingCustomerParty().getParty().getPostalAddress().getCountry().setIdentificationCode(new IdentificationCodeType());
        eInv.getAccountingCustomerParty().getParty().getPostalAddress().getCountry().getIdentificationCode().setValue(eInvCountry);

        DeliveryType delivery=new DeliveryType();
        delivery.setActualDeliveryDate(new ActualDeliveryDateType());
        delivery.getActualDeliveryDate().setValue(eInv.getIssueDate().getValue());
        delivery.setDeliveryLocation(new LocationType());
        delivery.getDeliveryLocation().setAddress(eInv.getAccountingCustomerParty().getParty().getPostalAddress());

        eInv.getDelivery().add(delivery);

        PartyTaxSchemeType partyTaxScheme=new PartyTaxSchemeType();
        partyTaxScheme.setCompanyID(new CompanyIDType());

        String vatNumber = order.getBilling().getVatNumber();
        partyTaxScheme.getCompanyID().setValue(isMissingVatNumber(vatNumber)
                ? invoiceSetting.apply("AccountingCustomerPartyVAT") : italy ? CountryProfileInvoice.italyIdentifier(vatNumber) : vatNumber);

        partyTaxScheme.setTaxScheme(new TaxSchemeType());
        partyTaxScheme.getTaxScheme().setID(new IDType());
        partyTaxScheme.getTaxScheme().getID().setValue("VAT");
        if(!invoiceSetting.apply("CompanyIDSchemeID").isEmpty())
            partyTaxScheme.getTaxScheme().getID().setSchemeID(invoiceSetting.apply("CompanyIDSchemeID"));
        eInv.getAccountingCustomerParty().getParty().getPartyTaxScheme().add(partyTaxScheme);

        PartyLegalEntityType partyLegalEntityType1=new PartyLegalEntityType();
        partyLegalEntityType1.setRegistrationName(new RegistrationNameType());
        partyLegalEntityType1.getRegistrationName().setValue(profileRoute != null || EInvoiceRouting.verifiedBusiness(order.getBilling())
                ? order.getBilling().getCompany() : store.getStorename());
        partyLegalEntityType1.setCompanyID(new CompanyIDType());
        partyLegalEntityType1.getCompanyID().setValue( partyTaxScheme.getCompanyID().getValue());
        if(!invoiceSetting.apply("CompanyIDSchemeID").isEmpty())
            partyLegalEntityType1.getCompanyID().setSchemeID(invoiceSetting.apply("CompanyIDSchemeID"));
        eInv.getAccountingCustomerParty().getParty().getPartyLegalEntity().add(partyLegalEntityType1);

        PartyTaxSchemeType partyTaxSchemeType= new PartyTaxSchemeType();
        partyTaxSchemeType.setRegistrationName(new RegistrationNameType());
        partyTaxSchemeType.getRegistrationName().setValue(order.getBilling().getCompany());
        partyTaxSchemeType.setCompanyID(new CompanyIDType());

        ContactType contactCust=new ContactType();
        contactCust.setName(new NameType());
        contactCust.getName().setValue(profileRoute == Route.NETHERLANDS_B2G ? order.getBilling().getCompany()
                : order.getBilling().getFirstName()+" "+order.getBilling().getLastName());
        contactCust.setTelephone(new TelephoneType());
        contactCust.getTelephone().setValue(order.getBilling().getTelephone());
        contactCust.setElectronicMail(new ElectronicMailType());
        contactCust.getElectronicMail().setValue(order.getCustomerEmailAddress());
        eInv.getAccountingCustomerParty().getParty().setContact(contactCust);

        PaymentMeansType paymentMean=new PaymentMeansType();
        paymentMean.setPaymentMeansCode(new PaymentMeansCodeType());
        paymentMean.getPaymentMeansCode().setName(invoiceSetting.apply("PaymentMeansCode"));
        paymentMean.getPaymentMeansCode().setValue(invoiceSetting.apply("PaymentMeansValue"));
        PaymentIDType paymentId = new PaymentIDType();
        paymentId.setValue(invoiceSetting.apply("PaymentId"));
        paymentMean.getPaymentID().add(paymentId);
        paymentMean.setPayeeFinancialAccount(new FinancialAccountType());
        paymentMean.getPayeeFinancialAccount().setID(new IDType());
        paymentMean.getPayeeFinancialAccount().getID().setValue("DE75512108001245126199");
        paymentMean.getPayeeFinancialAccount().setName(new NameType());
        paymentMean.getPayeeFinancialAccount().getName().setValue("[Payment account name]");
        paymentMean.getPayeeFinancialAccount().setFinancialInstitutionBranch(new BranchType());
        paymentMean.getPayeeFinancialAccount().getFinancialInstitutionBranch().setID(new IDType());
        paymentMean.getPayeeFinancialAccount().getFinancialInstitutionBranch().getID().setValue(invoiceSetting.apply("FinancialInstitutionBranch"));
        eInv.getPaymentMeans().add(paymentMean);


        UBLExtensionsType ublextensionspaymentTerm=new UBLExtensionsType();
        UBLExtensionType ublExtensionpaymentTerm=new UBLExtensionType();
        PaymentTermsExtensionType paymentTermsExtensionType=new PaymentTermsExtensionType();
        paymentTermsExtensionType.setPaymentTermsCode(invoiceSetting.apply("PaymentTermsCode"));
        ublExtensionpaymentTerm.setExtensionContent(new ExtensionContentType());
        ublExtensionpaymentTerm.getExtensionContent().setAny(paymentTermsExtensionType);

        ublextensionspaymentTerm.getUBLExtension().add(ublExtensionpaymentTerm);
        PaymentTermsType paymentTermsType=new PaymentTermsType();

        paymentTermsType.setUBLExtensions(ublextensionspaymentTerm);

        NoteType note=new NoteType();
        note.setValue(invoiceSetting.apply("PaymentTermsNote"));
        paymentTermsType.getNote().add(note);
        eInv.getPaymentTerms().add(paymentTermsType);



     //   TaxAmountType taxAmountHeader=new TaxAmountType();
      //  taxAmountHeader.setCurrencyID(currencyDetails.currency_code);
       // taxAmountHeader.setValue(BigDecimal.valueOf(0));

        MonetaryTotalType legalMonetaryTotal=new MonetaryTotalType();
        legalMonetaryTotal.setLineExtensionAmount(new LineExtensionAmountType());
        legalMonetaryTotal.getLineExtensionAmount().setCurrencyID(currencyDetails.currency_code);
        legalMonetaryTotal.getLineExtensionAmount().setValue(BigDecimal.valueOf(0));

        legalMonetaryTotal.setTaxExclusiveAmount(new TaxExclusiveAmountType());
        legalMonetaryTotal.getTaxExclusiveAmount().setCurrencyID(currencyDetails.currency_code);
        legalMonetaryTotal.getTaxExclusiveAmount().setValue(BigDecimal.valueOf(0));

        legalMonetaryTotal.setTaxInclusiveAmount(new TaxInclusiveAmountType());
        legalMonetaryTotal.getTaxInclusiveAmount().setCurrencyID(currencyDetails.currency_code);
        legalMonetaryTotal.getTaxInclusiveAmount().setValue(BigDecimal.valueOf(0));

        legalMonetaryTotal.setPayableAmount (new PayableAmountType());
        legalMonetaryTotal.getPayableAmount().setCurrencyID(currencyDetails.currency_code);
        legalMonetaryTotal.getPayableAmount().setValue(BigDecimal.valueOf(0));

        TaxTotalType taxTotalHeader=new TaxTotalType();
        taxTotalHeader.setTaxAmount(new TaxAmountType());
        taxTotalHeader.getTaxAmount().setCurrencyID(currencyDetails.currency_code);
        taxTotalHeader.getTaxAmount().setValue(BigDecimal.valueOf(0));

        var orderProductsBySku = orderProductsBySku(order);
        var rule = InvoiceClassificationRule.forRoute(EInvoiceRouting.countryCode(store.getCountry()), order.getBilling().getBuyerType());
        var selected = order.getInvoiceLineCodes() == null ? null : InvoiceLineCodes.read(order.getInvoiceLineCodes(), rule);
        Integer cont=0;
        for (LineItem itemProduct :vertexResponse.data.getlineItems()) {
            TaxTotalType taxTotalItem=new TaxTotalType();
            var merchandise = invoiceItem(itemProduct, orderProductsBySku, descriptionsBySku, order.getMerchant(), customer);
            if (selected != null && merchandise.shipping() && itemProduct.extendedPrice.signum() == 0) continue;

            InvoiceLineType invoiceLine=new InvoiceLineType();
            invoiceLine.setID(new IDType());
            invoiceLine.getID().setValue(String.valueOf(cont++));
            invoiceLine.setInvoicedQuantity(new InvoicedQuantityType());
            invoiceLine.getInvoicedQuantity().setValue(BigDecimal.valueOf(itemProduct.quantity.value).setScale(decimalScale, RoundingMode.HALF_UP));
            if (itemProduct.quantity.unitOfMeasure==null)
            invoiceLine.getInvoicedQuantity().setUnitCode(franceB2b || peppolOrder || profileRoute == Route.NETHERLANDS_B2G
                    || profileRoute == Route.SWEDEN_B2G || merchandise.orderedProduct() != null || merchandise.shipping() ? "C62" : "MTK");
            else
                invoiceLine.getInvoicedQuantity().setUnitCode(itemProduct.quantity.unitOfMeasure);
            invoiceLine.setLineExtensionAmount(new LineExtensionAmountType());
            invoiceLine.getLineExtensionAmount().setCurrencyID(currencyDetails.currency_code);
            invoiceLine.getLineExtensionAmount().setValue(itemProduct.extendedPrice.multiply(currencyDetails.amount).setScale(decimalScale, RoundingMode.HALF_UP));



            invoiceLine.setItem(new ItemType());
            invoiceLine.getItem().setName(new NameType());
            invoiceLine.getItem().getName().setValue(merchandise.name());
            DescriptionType description =new DescriptionType();
            description.setValue(merchandise.description());
            invoiceLine.getItem().getDescription().add(description);
            if (merchandise.sku() != null) {
                var sellerItem = new ItemIdentificationType();
                sellerItem.setID(new IDType());
                sellerItem.getID().setValue(merchandise.sku());
                invoiceLine.getItem().setSellersItemIdentification(sellerItem);
            }

            invoiceLine.setPrice(new PriceType());
            UBLExtensionsType ublExtensionsPrice=new UBLExtensionsType();
            UBLExtensionType ublExtensionPrice=new UBLExtensionType();
            ExtensionContentType extensionContentPrice=new ExtensionContentType();
            com.salesmanager.core.business.services.tax.ecosio.vrbl.vertexinc.vrbl.extensioncomponent._1.PriceExtensionType priceExtention=new com.salesmanager.core.business.services.tax.ecosio.vrbl.vertexinc.vrbl.extensioncomponent._1.PriceExtensionType();
            priceExtention.setPriceAmountBeforeAllowanceCharge(new AmountType());
            BigDecimal unitPrice = itemProduct.extendedPrice.multiply(currencyDetails.amount)
                    .divide(BigDecimal.valueOf(itemProduct.quantity.value),
                            preview ? 6 : decimalScale, RoundingMode.HALF_UP);
            priceExtention.getPriceAmountBeforeAllowanceCharge().setValue(unitPrice);
            priceExtention.getPriceAmountBeforeAllowanceCharge().setCurrencyID(currencyDetails.currency_code);
            extensionContentPrice.setAny(priceExtention);
            ublExtensionPrice.setExtensionContent(extensionContentPrice);
            ublExtensionsPrice.getUBLExtension().add(ublExtensionPrice);
            invoiceLine.getPrice().setUBLExtensions(ublExtensionsPrice);

            invoiceLine.getPrice().setPriceAmount(new PriceAmountType());
            invoiceLine.getPrice().getPriceAmount().setValue(unitPrice);
            invoiceLine.getPrice().getPriceAmount().setCurrencyID(currencyDetails.currency_code);


            // Freight is a service. A goods HS code must never be copied to it.
            var mapped = selected == null || (merchandise.shipping() && rule == InvoiceClassificationRule.AE)
                    ? null : selected.line(merchandise.shipping() ? "SHIPPING" : merchandise.sku());
            if (mapped != null) {
                var group = new CommodityClassificationType();
                var code = new ItemClassificationCodeType();
                code.setValue(mapped.code());
                code.setListID(rule.listId);
                if (rule == InvoiceClassificationRule.DK) code.setListVersionID("26.08.01");
                if (rule == InvoiceClassificationRule.AE) {
                    var type = new CommodityCodeType();
                    type.setValue("G");
                    group.setCommodityCode(type);
                }
                group.setItemClassificationCode(code);
                invoiceLine.getItem().getCommodityClassification().add(group);
                if (!mapped.unit().isBlank()) invoiceLine.getInvoicedQuantity().setUnitCode(mapped.unit());
            } else if (selected == null && profileRoute == null && !peppolOrder && !"MY".equals(eInvCountry)
                    && StringUtils.isNotBlank(invoiceSetting.apply("ItemClassificationCode"))) {
                var group = new CommodityClassificationType();
                var code = new ItemClassificationCodeType();
                code.setValue(invoiceSetting.apply("ItemClassificationCode"));
                code.setListID(invoiceSetting.apply("ItemClassificationListID"));
                group.setItemClassificationCode(code);
                invoiceLine.getItem().getCommodityClassification().add(group);
            }

            invoiceLine.setItemPriceExtension(new PriceExtensionType());
            invoiceLine.getItemPriceExtension().setAmount(new AmountType());
            invoiceLine.getItemPriceExtension().getAmount().setValue(itemProduct.extendedPrice.multiply(currencyDetails.amount).setScale(decimalScale, RoundingMode.HALF_UP));
            invoiceLine.getItemPriceExtension().getAmount().setCurrencyID(currencyDetails.currency_code);


            for (VtxTaxItem tax : CollectionUtils.emptyIfNull(itemProduct.getTaxes())) {
                TaxSubtotalType taxSubtotal = new TaxSubtotalType();


                TaxCategoryType taxCategory = new TaxCategoryType();
                taxCategory.setPercent(new PercentType());
                int percentScale = franceB2b ? 2 : Integer.parseInt(invoiceSetting.apply("DecimalScalePercent"));
                BigDecimal rate = BigDecimal.valueOf(tax.getNominalRate()).movePointRight(2);
                if (profileRoute == Route.SWEDEN_B2G) {
                    switch (rate.stripTrailingZeros().toPlainString()) {
                        case "6", "12", "25" -> { }
                        case "0" -> {
                            if (StringUtils.isBlank(tax.rateClassification)) {
                                throw new IllegalArgumentException("Swedish exempt VAT lines require an exemption reason.");
                            }
                        }
                        default -> throw new IllegalArgumentException("Swedish standard-rated VAT lines must use 6%, 12% or 25%.");
                    }
                }
                taxCategory.getPercent().setValue(rate.setScale(percentScale, RoundingMode.HALF_UP));

                TaxableAmountType taxableAmount = new TaxableAmountType();
                taxableAmount.setCurrencyID(currencyDetails.currency_code);
                taxableAmount.setValue(BigDecimal.valueOf(tax.taxable).multiply(currencyDetails.amount).setScale(decimalScale, RoundingMode.HALF_UP));
                taxSubtotal.setTaxableAmount(taxableAmount);

                TaxAmountType taxAmountItem = new TaxAmountType();
                taxAmountItem.setCurrencyID(currencyDetails.currency_code);
                taxAmountItem.setValue(taxableAmount.getValue().multiply(taxCategory.getPercent().getValue().divide(new BigDecimal(100))).setScale(japan ? 0 : decimalScale, RoundingMode.HALF_UP));
                taxSubtotal.setTaxAmount(taxAmountItem);

                TaxInclusiveAmountType taxInclusiveAmountItem = new TaxInclusiveAmountType();
                taxInclusiveAmountItem.setCurrencyID(currencyDetails.currency_code);
                taxInclusiveAmountItem.setValue(taxableAmount.getValue().add(taxAmountItem.getValue()));
                taxSubtotal.setTaxInclusiveAmount(taxInclusiveAmountItem);



                taxCategory.setID(new IDType());
                taxCategory.getID().setValue(japan && rate.compareTo(BigDecimal.valueOf(8)) == 0
                        ? "AA" : invoiceSetting.apply("TaxCategoryId"));

                if (BigDecimal.valueOf(tax.getNominalRate()).equals(BigDecimal.valueOf(0.0))) {
                    taxCategory.getID().setValue(invoiceSetting.apply("TaxCategoryId_E"));
                    TaxExemptionReasonType taxExemptionReasonType = new TaxExemptionReasonType();
                    taxExemptionReasonType.setValue(tax.rateClassification);
                    taxCategory.getTaxExemptionReason().add(taxExemptionReasonType);

                    TaxExemptionReasonCodeType taxExemptionReasonCodeType = new TaxExemptionReasonCodeType();
                    taxExemptionReasonCodeType.setValue(invoiceSetting.apply("TaxExemptionReasonCode"));
                    if (profileRoute != Route.NETHERLANDS_B2G && profileRoute != Route.SWEDEN_B2G)
                        taxCategory.setTaxExemptionReasonCode(taxExemptionReasonCodeType);

                }

                TaxSchemeType taxSchemeItem = new TaxSchemeType();
                taxSchemeItem.setID(new IDType());
                taxSchemeItem.getID().setValue(invoiceSetting.apply("TaxSchemeID"));
                taxCategory.setTaxScheme(taxSchemeItem);

                invoiceLine.getItem().getClassifiedTaxCategory().add(taxCategory);
                taxSubtotal.setTaxCategory(taxCategory);

                if (itemProduct.fairMarketValue != null) {
                    taxTotalItem.setRoundingAmount(new RoundingAmountType());
                    taxTotalItem.getRoundingAmount().setValue(itemProduct.fairMarketValue.multiply(currencyDetails.amount)
                            .setScale(decimalScale, RoundingMode.HALF_UP));
                    taxTotalItem.getRoundingAmount().setCurrencyID(currencyDetails.currency_code);
                }

                taxTotalItem.setTaxAmount(new TaxAmountType());
                taxTotalItem.getTaxAmount().setValue(taxableAmount.getValue().multiply(taxCategory.getPercent().getValue().divide(new BigDecimal(100))).setScale(decimalScale, RoundingMode.HALF_UP));
                taxTotalItem.getTaxAmount().setCurrencyID(currencyDetails.currency_code);

                taxTotalItem.getTaxSubtotal().add(taxSubtotal);
                taxTotalHeader.getTaxSubtotal().add(taxSubtotal);


                //     taxTotalHeader.getTaxAmount().setValue(taxTotalHeader.getTaxAmount().getValue().add(taxSubtotal.getTaxAmount().getValue()));

            }
        legalMonetaryTotal.getLineExtensionAmount().setValue( legalMonetaryTotal.getLineExtensionAmount().getValue().add(invoiceLine.getLineExtensionAmount().getValue()));
        legalMonetaryTotal.getTaxExclusiveAmount().setValue( legalMonetaryTotal.getTaxExclusiveAmount().getValue().add(invoiceLine.getLineExtensionAmount().getValue()));

        if (taxTotalItem.getTaxAmount() != null) {
            invoiceLine.getTaxTotal().add(taxTotalItem);
        }
        eInv.getInvoiceLine().add(invoiceLine);
        }

        taxTotalHeader = addOrUpdateItem(taxTotalHeader, japan ? 0 : decimalScale);//merge duplicated values for taxsubtotals from the header
        legalMonetaryTotal.getLineExtensionAmount().setValue( legalMonetaryTotal.getLineExtensionAmount().getValue().setScale(decimalScale, RoundingMode.HALF_UP));
        legalMonetaryTotal.getTaxExclusiveAmount().setValue( legalMonetaryTotal.getTaxExclusiveAmount().getValue().setScale(decimalScale, RoundingMode.HALF_UP));

        legalMonetaryTotal.getTaxInclusiveAmount().setValue( legalMonetaryTotal.getTaxExclusiveAmount().getValue().add(  taxTotalHeader.getTaxAmount().getValue()));
        legalMonetaryTotal.getPayableAmount().setValue( legalMonetaryTotal.getTaxExclusiveAmount().getValue().add( taxTotalHeader.getTaxAmount().getValue()));


        eInv.setLegalMonetaryTotal(legalMonetaryTotal);
      //  taxTotalHeader.setTaxAmount(taxAmountHeader);
        eInv.getTaxTotal().add(taxTotalHeader);



        if (peppolCheckout || profileRoute != null || franceB2b) {
            BigDecimal committedVat = vertexResponse.data.getlineItems().stream()
                    .map(line -> BigDecimal.valueOf(line.getTaxes().getFirst().getTaxAmount()).setScale(2, RoundingMode.HALF_UP))
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal committedNet = vertexResponse.data.getlineItems().stream()
                    .map(line -> line.extendedPrice.setScale(2, RoundingMode.HALF_UP))
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal expectedTotal = committedNet.add(committedVat);
            if (order.getTotal() == null || expectedTotal.compareTo(order.getTotal()) != 0) {
                throw new IllegalStateException("The invoice lines do not reconcile to the checkout total.");
            }
            expectedTotal = expectedTotal.multiply(currencyDetails.amount).setScale(decimalScale, RoundingMode.HALF_UP);
            BigDecimal rounding = expectedTotal.subtract(legalMonetaryTotal.getPayableAmount().getValue());
            if (rounding.signum() != 0) {
                var roundingAmount = new PayableRoundingAmountType();
                roundingAmount.setCurrencyID(currencyDetails.currency_code);
                roundingAmount.setValue(rounding);
                legalMonetaryTotal.setPayableRoundingAmount(roundingAmount);
                legalMonetaryTotal.getPayableAmount().setValue(expectedTotal);
            }
        }
        if (profileRoute == Route.NETHERLANDS_B2G) {
            eInv.setUBLVersionID(new UBLVersionIDType());
            eInv.getUBLVersionID().setValue("2.1");
            CountryProfileInvoice.applyDutchParty(eInv.getAccountingSupplierParty().getParty(), true);
            CountryProfileInvoice.applyDutchParty(eInv.getAccountingCustomerParty().getParty(), false);
            invoiceExtension.getRoutingDetails().setReceiverDetails(null);
            invoiceExtension.setProcessDetails(null);
            // Keep the Dutch Peppol lines compatible with UBL 2.1. The invoice
            // tax breakdown and the item's classified tax category carry the VAT.
            for (var line : eInv.getInvoiceLine()) {
                line.getTaxTotal().clear();
                line.getPrice().setUBLExtensions(null);
                line.setItemPriceExtension(null);
            }
            eInv.getAccountingCustomerParty().setSupplierAssignedAccountID(null);
            eInv.getNote().clear();
            eInv.getPaymentTerms().clear();
            paymentMean.getPaymentMeansCode().setName(null);
            paymentMean.getPaymentID().clear();
            paymentMean.setPayeeFinancialAccount(null);
        } else if (profileRoute == Route.SWEDEN_B2G) {
            invoiceExtension.getRoutingDetails().setSender(sellerVat);
            invoiceExtension.getRoutingDetails().setReceiverDetails(null);
            invoiceExtension.setProcessDetails(null);
            CountryProfileInvoice.applySwedishParty(eInv.getAccountingSupplierParty().getParty(), sellerVat);
            CountryProfileInvoice.applySwedishParty(eInv.getAccountingCustomerParty().getParty(), order.getBilling().getVatNumber());
            eInv.getAccountingCustomerParty().setSupplierAssignedAccountID(null);
            eInv.setOrderReference(null);
            eInv.getNote().clear();
            eInv.getPaymentMeans().clear();
            eInv.getPaymentTerms().clear();
            for (var line : eInv.getInvoiceLine()) {
                line.getTaxTotal().clear();
                line.getPrice().setUBLExtensions(null);
                line.setItemPriceExtension(null);
            }
        } else if (profileRoute == Route.GREECE_B2G) {
            GreeceInvoice.apply(eInv, invoiceExtension, order, sellerVat);
        } else if (profileRoute != null && "RO".equals(profileRoute.country())) {
            RomaniaInvoice.apply(eInv, invoiceExtension, store, order.getBilling());
        } else if (franceB2b) {
            invoiceExtension.getRoutingDetails().setSender(HardcodedValueFetcher.sandboxValue("FR", "Sender", configuration));
            setFranceCheckoutParty(eInv.getAccountingSupplierParty().getParty(), store.getStorename(), "Sender", configuration);
            setFranceCheckoutParty(eInv.getAccountingCustomerParty().getParty(), order.getBilling().getCompany(), "Receiver", configuration);
            eInv.getAccountingCustomerParty().setSupplierAssignedAccountID(null);
            eInv.setBuyerReference(null);
            eInv.getNote().clear();
            eInv.getPaymentTerms().clear();
            paymentMean.getPaymentMeansCode().setValue("10");
            paymentMean.getPaymentMeansCode().setName(null);
            paymentMean.getPaymentID().clear();
            paymentMean.setPayeeFinancialAccount(null);
        } else if (peppolCheckout) {
            PeppolCheckoutInvoice.apply(eInv, invoiceExtension, order, store, configuration,
                    PeppolCheckoutInvoice.Country.forCode(eInvCountry), peppolReceiver);
        } else if (SlovakiaInvoice.RECEIVER.equals(peppolReceiver)) {
            SlovakiaInvoice.apply(eInv, invoiceExtension, order, store, configuration);
        } else if (belgium) {
            BelgiumInvoice.apply(eInv, invoiceExtension, order, store, configuration);
        } else if (peppolOrder) {
            GermanyInvoice.apply(eInv, invoiceExtension, order, store, configuration, peppolReceiver);
        }

        return eInv;
    }

    private String createElectronicInvoice(Order order, Customer customer, VtxTaxCalc vertexResponse, MerchantStore store,
            String TaxamoUrlInvoice, Path outputDirectory, TaxConfiguration configuration, boolean franceB2b,
            String peppolReceiver, Route sandboxRoute) {
        var eInv = buildElectronicInvoice(order, customer, vertexResponse, store, TaxamoUrlInvoice, configuration,
                franceB2b, peppolReceiver, new HashMap<>(), null);
        boolean preview = franceB2b || peppolReceiver != null;
        String eInvCountry = order.getBilling().getCountry().getIsoCode();
        var invoiceExtension = (InvoiceExtensionType) eInv.getUBLExtensions().getUBLExtension().getFirst()
                .getExtensionContent().getAny();

        /*prepare the XML*/
        String fileKey = preview ? previewKey(order, store) : order.getId().toString();
        String filename = "eInvXMLfile_" + fileKey + "_" + eInvCountry + ".xml";
        File file = outputDirectory.resolve(filename).toFile();
        try {
            Marshaller jaxbMarshaller = createInvoiceMarshaller();
            JAXBElement<InvoiceType> root = new ObjectFactory().createInvoice(eInv);

            if (sandboxRoute != null) {
                if (sandboxRoute.profileReceiverRequired()) {
                    invoiceExtension.getRoutingDetails().setReceiver(franceSandbox.checkoutReceiver(sandboxRoute, configuration));
                }
            }
            byte[] xml = null;
            boolean franceGovernment = Route.FRANCE_B2G.receiver().equals(peppolReceiver);
            if (sandboxRoute != null || franceB2b || franceGovernment || Route.SPAIN_B2G.receiver().equals(peppolReceiver)) {
                var payload = new ByteArrayOutputStream();
                jaxbMarshaller.marshal(root, payload);
                xml = payload.toByteArray();
                if (franceB2b || franceGovernment) {
                    xml = FranceFlux.xml(xml, franceB2b ? Route.FRANCE_CHECKOUT : Route.FRANCE_B2G, configuration);
                }
                if (Route.SPAIN_B2G.receiver().equals(peppolReceiver)) xml = SpainFacturaE.checkoutXml(xml);
            }
            if (sandboxRoute != null) {
                if (localVrblEnabled(sandboxRoute, configuration)) saveVrblDraft(order, xml);
                var receipt = franceSandbox.submitPeppolCheckout(sandboxRoute, xml, configuration, store.getId());
                order.setEInvoiceRestCall(receipt.restCall());
                return receipt.reference(sandboxRoute).storedValue();
            }
            if (preview) {
                Files.createDirectories(outputDirectory);
                Path draft = Files.createTempFile(outputDirectory, "invoice-", ".tmp");
                try {
                    if (xml != null) Files.write(draft, xml);
                    else jaxbMarshaller.marshal(root, draft.toFile());
                    Files.move(draft, file.toPath(), StandardCopyOption.REPLACE_EXISTING);
                    appendInvoiceHistory(order, CheckoutInvoiceOutcome.DRAFT_SAVED.name(), "Electronic invoice draft saved locally.");
                } finally {
                    Files.deleteIfExists(draft);
                }
                return null;
            }
            jaxbMarshaller.marshal(root, file);


        } catch (JAXBException | IOException e) {
            throw new RuntimeException(e);
        }

        try {
            String token = electronicInvoices.token(configuration);
            HttpPost request = new HttpPost(configuration.getTaxEinvURL());
            request.setEntity(MultipartEntityBuilder.create()
                    .addBinaryBody("payload", file, ContentType.create("application/xml"), file.getName())
                    .build());
            request.setHeader("Authorization", "Bearer " + token);
            String invoiceXml;
            try (var input = Files.newInputStream(file.toPath())) {
                invoiceXml = InvoiceRestCall.xml(input.readNBytes(InvoiceRestCall.MAX_XML_BYTES + 1));
            }
            return IntegrationHttpClient.CLIENT.execute(request, response -> {
                int status = response.getCode();
                if (status < 200 || status >= 300 || response.getEntity() == null) {
                    recordInvoiceFailure(order, true);
                    order.setEInvoiceRestCall(InvoiceRestCall.format(
                            "Vertex VRBL submission", "POST", configuration.getTaxEinvURL(), status, invoiceXml,
                            "Vertex did not return an invoice document ID."));
                    LOGGER.warn("Vertex e-invoice submission for order {} returned HTTP {}", order.getId(), status);
                    return null;
                }
                UUID documentId = VertexEInvoiceDocuments.documentId(
                        EntityUtils.toString(response.getEntity(), StandardCharsets.UTF_8));
                order.setEInvoiceRestCall(InvoiceRestCall.format(
                        "Vertex VRBL submission", "POST", configuration.getTaxEinvURL(), status, invoiceXml,
                        documentId == null ? "Vertex did not return an invoice document ID."
                                : "{\"documentId\":\"" + documentId + "\"}"));
                if (documentId == null) {
                    recordInvoiceFailure(order, true);
                    LOGGER.warn("Vertex e-invoice submission for order {} did not return a document ID", order.getId());
                    return null;
                }
                return documentId.toString();
            });
        } catch (IOException e) {
            throw new IllegalStateException("Vertex e-invoice submission failed for order " + order.getId(), e);
        }
    }

    private static boolean localVrblEnabled(Route route, TaxConfiguration configuration) {
        return configuration != null && switch (route.country()) {
            case "FR" -> route.authority() ? configuration.isPeppolCheckoutPreview() : configuration.isFranceB2bPreview();
            case "DE" -> configuration.isGermanyInvoicePreview();
            case "BE" -> configuration.isBelgiumInvoicePreview();
            case "SK" -> configuration.isSlovakiaInvoicePreview();
            default -> configuration.isPeppolCheckoutPreview();
        };
    }

    private static void setFranceCheckoutParty(PartyType party, String company, String prefix, TaxConfiguration configuration) {
        var vat = party.getPartyTaxScheme().getFirst().getCompanyID();
        vat.setValue(PeppolOrderInvoice.compact(vat.getValue()));
        String siren = FranceFlux.siren(vat.getValue());
        String registered = HardcodedValueFetcher.sandboxValue("FR", prefix + "EndpointID", configuration);
        String scheme = HardcodedValueFetcher.sandboxValue("FR", prefix + "EndpointIDSchemeID", configuration);
        party.setEndpointID(new EndpointIDType());
        party.getEndpointID().setSchemeID("0225");
        party.getEndpointID().setValue(FranceFlux.endpoint(scheme, registered, false) && registered.startsWith(siren)
                ? registered : siren);
        party.getPostalAddress().setCountrySubentity(null);
        var contact = party.getContact();
        contact.setTelefax(null);
        if (StringUtils.isBlank(contact.getTelephone().getValue())) contact.setTelephone(null);
        if (StringUtils.isBlank(contact.getElectronicMail().getValue())) contact.setElectronicMail(null);
        party.getPartyName().getFirst().getName().setValue(company);
    }

    private void attachTaxamoInvoicePdf(InvoiceType invoice, Long orderId, String country, String invoiceUrl) {
        TaxamoClient.InvoicePdf pdf;
        try {
            pdf = TaxamoClient.downloadInvoicePdf(invoiceUrl);
        } catch (TaxamoClient.Failure e) {
            // France permits a structured invoice without a supporting PDF.
            if ("FR".equals(country) && !Thread.currentThread().isInterrupted()) {
                LOGGER.warn("Submitting the French e-invoice for order {} without its supporting PDF. {}", orderId, e.getMessage());
                return;
            }
            throw new IllegalStateException("Could not attach the Taxamo invoice PDF for order " + orderId
                    + ". " + e.getMessage(), e);
        }

        DocumentReferenceType reference = new DocumentReferenceType();
        reference.setID(new IDType());
        reference.getID().setValue(orderId.toString());
        String schemeId = getHardcodedValue(country, "documentReferenceSchemeId");
        if (!schemeId.isEmpty()) {
            reference.getID().setSchemeID(schemeId);
        }
        DocumentDescriptionType description = new DocumentDescriptionType();
        description.setValue(getHardcodedValue(country, "DocumentDescription"));
        reference.getDocumentDescription().add(description);
        DocumentTypeType documentType = new DocumentTypeType();
        documentType.setValue(getHardcodedValue(country, "DocumentTypeCodeType"));
        reference.getDocumentType().add(documentType);

        AttachmentType attachment = new AttachmentType();
        EmbeddedDocumentBinaryObjectType embedded = new EmbeddedDocumentBinaryObjectType();
        embedded.setValue(pdf.bytes());
        embedded.setMimeCode("application/pdf");
        embedded.setFilename(orderId + ".pdf");
        attachment.setEmbeddedDocumentBinaryObject(embedded);

        ExternalReferenceType external = new ExternalReferenceType();
        external.setURI(new URIType());
        external.getURI().setValue(pdf.url());
        attachment.setExternalReference(external);
        reference.setAttachment(attachment);
        invoice.getAdditionalDocumentReference().add(reference);
    }

    private  TaxTotalType  addOrUpdateItem(TaxTotalType taxTotalHeader, int decimalScale) {
        // Search for an existing item with the same name
        if (taxTotalHeader == null || taxTotalHeader.getTaxSubtotal() == null) {
            return taxTotalHeader;
        }

        Map<String, TaxSubtotalType> taxMap = new HashMap<>();
        List<TaxSubtotalType> mergedList = new ArrayList<>();

        for (TaxSubtotalType taxSubtotal : taxTotalHeader.getTaxSubtotal() ) {//Merge repeated values
            TaxCategoryType category = taxSubtotal.getTaxCategory();
            if (category == null || category.getID() == null || category.getPercent() == null) {
                continue;
            }

            String key = category.getID().getValue() + "-" +category.getTaxScheme().getID().getValue() + "-" + category.getPercent().getValue();

            if (taxMap.containsKey(key)) {
                // Merge tax amounts
                TaxSubtotalType existing = taxMap.get(key);
                existing.getTaxableAmount().setValue(existing.getTaxableAmount().getValue().add( taxSubtotal.getTaxableAmount().getValue()));
                existing.getTaxAmount().setValue( existing.getTaxableAmount().getValue().multiply(category.getPercent().getValue()).divide(new BigDecimal(100)).setScale(decimalScale, RoundingMode.HALF_UP));;

            } else {
                TaxSubtotalType newTaxSuTotal=new TaxSubtotalType();
                newTaxSuTotal.setTaxAmount(new TaxAmountType());
                newTaxSuTotal.setTaxableAmount(new TaxableAmountType());
                newTaxSuTotal.getTaxAmount().setValue(taxSubtotal.getTaxAmount().getValue());
                newTaxSuTotal.getTaxAmount().setCurrencyID(taxSubtotal.getTaxAmount().getCurrencyID());
                newTaxSuTotal.getTaxableAmount().setValue(taxSubtotal.getTaxableAmount().getValue());
                newTaxSuTotal.getTaxableAmount().setCurrencyID(taxSubtotal.getTaxableAmount().getCurrencyID());
                newTaxSuTotal.setTaxCategory(taxSubtotal.getTaxCategory());
                taxMap.put(key, newTaxSuTotal);
                mergedList.add(newTaxSuTotal);
            }
        }



        taxTotalHeader.getTaxAmount().setValue(new BigDecimal(0));
        for (TaxSubtotalType taxSubtotal : mergedList ) {//calculate tax total amount
            taxTotalHeader.getTaxAmount().setValue(taxTotalHeader.getTaxAmount().getValue().add(taxSubtotal.getTaxAmount().getValue()));
        }


        taxTotalHeader.getTaxSubtotal().clear();
        taxTotalHeader.getTaxSubtotal().addAll( mergedList);
        return taxTotalHeader;
    };

/*


        taxTotalHeader.getTaxAmount().setValue(taxTotalHeader.getTaxAmount().getValue().add(newItem.getTaxAmount().getValue()));

        for (TaxSubtotalType item : taxTotalHeader.getTaxSubtotal()) {
            if (item.getTaxCategory().getTaxScheme().getID().getValue().equals(newItem.getTaxCategory().getTaxScheme().getID().getValue())
                    &&
                    item.getTaxCategory().getPercent().getValue().equals(newItem.getTaxCategory().getPercent().getValue())) {
                        // If found same Tax Rate , update the existing item's quantity and price
                       item.getTaxAmount().setValue(item.getTaxAmount().getValue().add(newItem.getTaxAmount().getValue()));
                       item.getTaxableAmount().setValue(item.getTaxableAmount().getValue().add(newItem.getTaxableAmount().getValue()));
                        return taxTotalHeader;
            }
         };

        taxTotalHeader.getTaxSubtotal().add(newItem);
        return taxTotalHeader;

    };*/





    public static byte[] getAsByteArray(String urlStr) throws IOException {

        java.net.URL url=new  java.net.URL(urlStr);
        java.net.URLConnection connection = url.openConnection();
        // Since you get a URLConnection, use it to get the InputStream
        InputStream in = connection.getInputStream();
        // Now that the InputStream is open, get the content length
        int contentLength = connection.getContentLength();

        // To avoid having to resize the array over and over and over as
        // bytes are written to the array, provide an accurate estimate of
        // the ultimate size of the byte array
        ByteArrayOutputStream tmpOut;
        if (contentLength != -1) {
            tmpOut = new ByteArrayOutputStream(contentLength);
        } else {
            tmpOut = new ByteArrayOutputStream(16384); // Pick some appropriate size
        }

        byte[] buf = new byte[512];
        while (true) {
            int len = in.read(buf);
            if (len == -1) {
                break;
            }
            tmpOut.write(buf, 0, len);
        }
        in.close();
        tmpOut.close(); // No effect, but good to do anyway to keep the metaphor alive

        return tmpOut.toByteArray();
    }
}
