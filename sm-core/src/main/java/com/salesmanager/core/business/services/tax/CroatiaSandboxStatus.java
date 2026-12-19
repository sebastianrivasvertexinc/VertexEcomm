package com.salesmanager.core.business.services.tax;

import com.fasterxml.jackson.databind.JsonNode;
import com.salesmanager.core.business.services.tax.VertexFranceSandbox.MessageStatus;
import org.w3c.dom.Element;

import java.io.IOException;
import java.util.Base64;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

public record CroatiaSandboxStatus(MessageStatus messageStatus, String buyerDelivery, String fiscalisation,
                                   String eReporting, String errorCode, boolean terminal) {
    private static final String EBMS = "http://docs.oasis-open.org/ebxml-msg/ebms/v3.0/ns/core/200704/";
    private static final String CROATIAN_TYPES = "http://www.porezna-uprava.gov.hr/fin/2024/types/";
    private static final String FISCALISATION = CROATIAN_TYPES + "eFiskalizacija";
    static final String REPORTING = CROATIAN_TYPES + "eIzvjestavanje";
    private static final String AUTHORITY_ACCEPTED = "Accepted by Croatian Tax Administration";
    static final int MAX_ENCODED_ACKNOWLEDGEMENT = 3 * 1024 * 1024;

    private enum Stage { DELIVERY, FISCALISATION, REPORTING }

    static CroatiaSandboxStatus from(MessageStatus status, JsonNode details, List<byte[]> documents) {
        Map<Stage, String> results = new EnumMap<>(Stage.class);
        var references = details.path("externalReferences");
        String deliveryId = references.path("PEPPOL_MESSAGE_ID").asText();
        for (byte[] document : documents) {
            readAcknowledgement(document, deliveryId, results);
        }
        String encoded = details.path("acknowledgment").asText();
        if (!encoded.isBlank() && encoded.length() <= MAX_ENCODED_ACKNOWLEDGEMENT) {
            try {
                readAcknowledgement(Base64.getDecoder().decode(encoded), deliveryId, results);
            } catch (IllegalArgumentException ignored) {
                // This message has no readable XML acknowledgement in its details.
            }
        }
        if (status == MessageStatus.TRANSMITTED && !deliveryId.isBlank()) {
            results.putIfAbsent(Stage.DELIVERY, "Transmitted to buyer access point (Vertex)");
        }
        var fiscalisationId = VertexEInvoiceDocuments.documentId(references.path("FISCALIZATION_ID").asText());
        if (fiscalisationId != null) {
            results.compute(Stage.FISCALISATION, (stage, outcome) -> outcome == null || AUTHORITY_ACCEPTED.equals(outcome)
                    ? AUTHORITY_ACCEPTED + ". ID " + fiscalisationId : outcome);
        }
        String errorCode = details.path("error").path("code").asText();
        if (!errorCode.matches("[A-Za-z0-9_-]{1,32}")) errorCode = "";
        return new CroatiaSandboxStatus(status,
                results.getOrDefault(Stage.DELIVERY, "No delivery confirmation returned"),
                results.getOrDefault(Stage.FISCALISATION, "No fiscalisation acknowledgement returned"),
                results.getOrDefault(Stage.REPORTING, status == MessageStatus.TRANSMITTED && fiscalisationId != null
                        ? "Awaiting payment" : "Payment reporting unavailable"), errorCode,
                status == MessageStatus.ERROR || (status.terminal()
                        && results.containsKey(Stage.DELIVERY) && results.containsKey(Stage.FISCALISATION)));
    }

    private static void readAcknowledgement(byte[] xml, String deliveryId, Map<Stage, String> results) {
        final Element root;
        try {
            root = InvoiceRestCall.parse(xml);
        } catch (IOException ignored) {
            return;
        }
        if ((root.getNamespaceURI() == null && "SignalMessage".equals(root.getLocalName()))
                || contains(root, EBMS, "SignalMessage")) {
            var references = root.getElementsByTagNameNS(EBMS, "RefToMessageId");
            if (references.getLength() == 1 && (deliveryId.isBlank() || deliveryId.equals(references.item(0).getTextContent().strip()))) {
                if (contains(root, EBMS, "Error")) {
                    results.put(Stage.DELIVERY, "AS4 returned a delivery error");
                } else if (contains(root, EBMS, "Receipt")) {
                    results.put(Stage.DELIVERY, "Buyer access point acknowledged receipt (AS4)");
                }
            }
        }
        readAuthorityResponse(root, FISCALISATION, "EvidentirajERacunOdgovor", Stage.FISCALISATION, results);
        readAuthorityResponse(root, REPORTING, "EvidentirajNaplatuOdgovor", Stage.REPORTING, results);
        readAuthorityResponse(root, REPORTING, "EvidentirajOdbijanjeOdgovor", Stage.REPORTING, results);
        readAuthorityResponse(root, REPORTING, "EvidentirajIsporukuZaKojuNijeIzdanERacunOdgovor", Stage.REPORTING, results);
    }

    private static void readAuthorityResponse(Element root, String namespace, String responseName, Stage stage,
                                              Map<Stage, String> results) {
        var responses = root.getElementsByTagNameNS(namespace, responseName);
        Element response = namespace.equals(root.getNamespaceURI()) && responseName.equals(root.getLocalName())
                ? root : responses.getLength() == 1 ? (Element) responses.item(0) : null;
        if (response == null) return;
        var accepted = response.getElementsByTagNameNS(namespace, "prihvacenZahtjev");
        if (accepted.getLength() != 1) return;
        switch (accepted.item(0).getTextContent().strip()) {
            case "true", "1" -> results.put(stage, AUTHORITY_ACCEPTED);
            case "false", "0" -> results.put(stage, "Rejected by Croatian Tax Administration");
            default -> { }
        }
    }

    private static boolean contains(Element root, String namespace, String name) {
        return (namespace.equals(root.getNamespaceURI()) && name.equals(root.getLocalName()))
                || root.getElementsByTagNameNS(namespace, name).getLength() > 0;
    }
}
