package com.salesmanager.core.business.services.tax;

import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.xml.sax.SAXException;
import org.xml.sax.helpers.DefaultHandler;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.StringWriter;
import java.util.Set;

/** Storefront diagnostics use the checkout REST box format and never include request headers. */
public final class InvoiceRestCall {
    public static final int MAX_XML_BYTES = 128 * 1024;
    private static final Set<String> VISIBLE_ATTRIBUTES = Set.of("currencyID", "unitCode", "schemeID", "languageID");

    private InvoiceRestCall() { }

    public static String format(String service, String method, String endpoint, int httpStatus,
                                String request, String response) {
        String safeEndpoint = endpoint.replaceAll("[?#].*$", "").replaceFirst("(://)[^/@]+@", "$1[REDACTED]@");
        String outcome = httpStatus > 0 ? "HTTP " + httpStatus : "NO RESPONSE";
        return service + " - " + method + " " + safeEndpoint + " - " + outcome
                + "\nRequest:\n" + request + "\nResponse:\n" + response;
    }

    public static String xml(byte[] xml) {
        if (xml.length > MAX_XML_BYTES) {
            return "Invoice XML exceeds the display limit.";
        }
        try {
            Element root = parse(xml);
            redact(root, 0);
            var factory = TransformerFactory.newInstance();
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_STYLESHEET, "");
            var transformer = factory.newTransformer();
            transformer.setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "yes");
            transformer.setOutputProperty(OutputKeys.INDENT, "yes");
            var output = new StringWriter();
            transformer.transform(new DOMSource(root), new StreamResult(output));
            return output.toString();
        } catch (Exception e) {
            return "Invoice XML could not be displayed safely.";
        }
    }

    public static Element parse(byte[] xml) throws IOException {
        if (xml.length > MAX_XML_BYTES) throw new IOException("Invoice XML exceeds the display limit.");
        return parseDocument(xml);
    }

    static Element parseDocument(byte[] xml) throws IOException {
        try {
            var parser = DocumentBuilderFactory.newDefaultNSInstance();
            parser.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            parser.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            parser.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            var builder = parser.newDocumentBuilder();
            builder.setErrorHandler(new DefaultHandler());
            return builder.parse(new ByteArrayInputStream(xml)).getDocumentElement();
        } catch (ParserConfigurationException | SAXException e) {
            throw new IOException("Invoice XML could not be read safely.", e);
        }
    }

    private static void redact(Element element, int depth) {
        if (depth >= 48 || Set.of("Attachment", "EmbeddedDocumentBinaryObject").contains(element.getLocalName())) {
            element.setTextContent("[REDACTED]");
        }
        var attributes = element.getAttributes();
        for (int index = 0; index < attributes.getLength(); index++) {
            var attribute = attributes.item(index);
            if (!XMLConstants.XMLNS_ATTRIBUTE_NS_URI.equals(attribute.getNamespaceURI())
                    && !(VISIBLE_ATTRIBUTES.contains(attribute.getLocalName())
                    && attribute.getNodeValue().matches("[A-Za-z0-9-]{1,10}"))) {
                attribute.setNodeValue("[REDACTED]");
            }
        }
        for (Node node = element.getFirstChild(); node != null; ) {
            Node next = node.getNextSibling();
            if (node instanceof Element child) {
                redact(child, depth + 1);
            } else if (node.getNodeType() == Node.TEXT_NODE || node.getNodeType() == Node.CDATA_SECTION_NODE) {
                String value = node.getNodeValue().strip();
                if (value.isEmpty()) {
                    element.removeChild(node);
                } else if (!visibleValue(element, value)) {
                    node.setNodeValue("[REDACTED]");
                }
            } else {
                element.removeChild(node);
            }
            node = next;
        }
    }

    private static boolean visibleValue(Element element, String value) {
        String name = element.getLocalName();
        return switch (name) {
            case "CustomizationID", "ProfileID" -> value.matches(
                    "urn:[A-Za-z0-9:._-]+(?:#(?:compliant|conformant)#urn:[A-Za-z0-9:._-]+){0,2}")
                    && value.length() <= 220;
            case "IssueDate", "DueDate", "TaxPointDate", "ActualDeliveryDate", "StartDate", "EndDate" ->
                    value.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}");
            case "DocumentCurrencyCode", "TaxCurrencyCode", "IdentificationCode", "InvoiceTypeCode",
                 "CreditNoteTypeCode", "PaymentMeansCode" -> value.matches("[A-Z]{2,3}|[0-9]{1,3}");
            case "ID" -> Set.of("TaxCategory", "ClassifiedTaxCategory", "TaxScheme").contains(
                    element.getParentNode().getLocalName()) && value.matches("[A-Z]{1,3}");
            default -> (name.endsWith("Amount") || name.endsWith("Quantity") || name.equals("Percent"))
                    && value.matches("-?[0-9]{1,16}(\\.[0-9]{1,10})?");
        };
    }
}
