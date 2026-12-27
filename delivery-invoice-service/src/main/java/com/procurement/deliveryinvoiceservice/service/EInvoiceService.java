package com.procurement.deliveryinvoiceservice.service;

import com.procurement.deliveryinvoiceservice.dto.EInvoiceDraftResponse;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.w3c.dom.Document;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.SAXException;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.xpath.XPath;
import javax.xml.xpath.XPathConstants;
import javax.xml.xpath.XPathExpressionException;
import javax.xml.xpath.XPathFactory;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

@Service
public class EInvoiceService {
    private static final long MAX_XML_BYTES = 5L * 1024 * 1024;

    public EInvoiceDraftResponse parse(MultipartFile file) {
        validate(file);
        try {
            Document document = secureDocumentBuilderFactory().newDocumentBuilder()
                .parse(new ByteArrayInputStream(file.getBytes()));
            XPath xpath = XPathFactory.newInstance().newXPath();
            List<EInvoiceDraftResponse.Line> lines = parseLines(document, xpath);
            BigDecimal total = decimal(first(document, xpath,
                "/*[local-name()='Invoice']/*[local-name()='LegalMonetaryTotal']/*[local-name()='PayableAmount']",
                "/*[local-name()='Invoice']/*[local-name()='LegalMonetaryTotal']/*[local-name()='TaxInclusiveAmount']",
                "//*[local-name()='GrandTotalAmount']",
                "//*[local-name()='InvoiceTotal']"));
            if (total == null && !lines.isEmpty()) {
                total = lines.stream()
                    .map(line -> value(line.getLineAmount()).add(value(line.getTaxAmount())))
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            }

            List<String> warnings = new ArrayList<>();
            String invoiceNumber = first(document, xpath,
                "/*[local-name()='Invoice']/*[local-name()='ID']",
                "//*[local-name()='InvoiceNumber']");
            String poReference = first(document, xpath,
                "/*[local-name()='Invoice']/*[local-name()='OrderReference']/*[local-name()='ID']",
                "//*[local-name()='PurchaseOrderReference']",
                "//*[local-name()='PurchaseOrderNumber']");
            String currency = first(document, xpath,
                "/*[local-name()='Invoice']/*[local-name()='DocumentCurrencyCode']",
                "//*[local-name()='InvoiceCurrencyCode']",
                "//*[local-name()='Currency']");
            if (invoiceNumber == null) warnings.add("Invoice number was not found in the XML.");
            if (poReference == null) warnings.add("Purchase-order reference was not found; select the PO manually.");
            if (total == null) warnings.add("Invoice total was not found; review and enter it manually.");
            if (lines.isEmpty()) warnings.add("No invoice lines were extracted; add lines manually for three-way matching.");

            return EInvoiceDraftResponse.builder()
                .detectedStandard(detectStandard(document))
                .sourceFilename(file.getOriginalFilename())
                .vendorInvoiceNumber(invoiceNumber)
                .purchaseOrderReference(poReference)
                .invoiceDate(date(first(document, xpath,
                    "/*[local-name()='Invoice']/*[local-name()='IssueDate']",
                    "//*[local-name()='InvoiceDate']")))
                .dueDate(date(first(document, xpath,
                    "/*[local-name()='Invoice']/*[local-name()='DueDate']",
                    "//*[local-name()='PaymentDueDate']")))
                .currency(currency)
                .invoiceAmount(total)
                .lines(lines)
                .validationWarnings(warnings)
                .build();
        } catch (ParserConfigurationException | SAXException | IOException | XPathExpressionException e) {
            throw new RuntimeException("The e-invoice XML could not be parsed: " + e.getMessage(), e);
        }
    }

    private List<EInvoiceDraftResponse.Line> parseLines(Document document, XPath xpath)
            throws XPathExpressionException {
        NodeList nodes = (NodeList) xpath.evaluate(
            "//*[local-name()='InvoiceLine' or local-name()='LineItem']",
            document,
            XPathConstants.NODESET);
        List<EInvoiceDraftResponse.Line> lines = new ArrayList<>();
        for (int i = 0; i < nodes.getLength(); i++) {
            Node line = nodes.item(i);
            BigDecimal quantity = decimal(first(line, xpath,
                ".//*[local-name()='InvoicedQuantity']",
                ".//*[local-name()='Quantity']"));
            BigDecimal lineAmount = decimal(first(line, xpath,
                "./*[local-name()='LineExtensionAmount']",
                ".//*[local-name()='LineTotalAmount']"));
            BigDecimal unitPrice = decimal(first(line, xpath,
                ".//*[local-name()='Price']/*[local-name()='PriceAmount']",
                ".//*[local-name()='UnitPrice']"));
            if (unitPrice == null && lineAmount != null && quantity != null && quantity.signum() != 0) {
                unitPrice = lineAmount.divide(quantity, 4, java.math.RoundingMode.HALF_UP);
            }
            lines.add(EInvoiceDraftResponse.Line.builder()
                .itemCode(first(line, xpath,
                    ".//*[local-name()='SellersItemIdentification']/*[local-name()='ID']",
                    ".//*[local-name()='StandardItemIdentification']/*[local-name()='ID']",
                    ".//*[local-name()='ItemCode']",
                    "./*[local-name()='ID']"))
                .description(first(line, xpath,
                    ".//*[local-name()='Item']/*[local-name()='Name']",
                    ".//*[local-name()='Description']"))
                .quantity(quantity)
                .unitPrice(unitPrice)
                .lineAmount(lineAmount)
                .taxAmount(decimal(first(line, xpath,
                    ".//*[local-name()='TaxTotal']/*[local-name()='TaxAmount']",
                    ".//*[local-name()='TaxAmount']")))
                .build());
        }
        return lines;
    }

    private DocumentBuilderFactory secureDocumentBuilderFactory() throws ParserConfigurationException {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
        factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
        factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
        factory.setXIncludeAware(false);
        factory.setExpandEntityReferences(false);
        factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
        factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
        return factory;
    }

    private String first(Object context, XPath xpath, String... expressions) throws XPathExpressionException {
        for (String expression : expressions) {
            String value = xpath.evaluate(expression, context);
            if (value != null && !value.isBlank()) return value.trim();
        }
        return null;
    }

    private BigDecimal decimal(String value) {
        if (value == null || value.isBlank()) return null;
        try {
            return new BigDecimal(value.trim().replace(",", ""));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private LocalDate date(String value) {
        if (value == null || value.isBlank()) return null;
        try {
            return LocalDate.parse(value.length() >= 10 ? value.substring(0, 10) : value);
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    private BigDecimal value(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private String detectStandard(Document document) {
        String namespace = document.getDocumentElement().getNamespaceURI();
        String root = document.getDocumentElement().getLocalName();
        if (namespace != null && namespace.toLowerCase().contains("ubl")) return "UBL";
        if ("CrossIndustryInvoice".equals(root)) return "UN/CEFACT CII";
        return "Generic XML invoice";
    }

    private void validate(MultipartFile file) {
        if (file == null || file.isEmpty()) throw new RuntimeException("E-invoice XML file is required");
        if (file.getSize() > MAX_XML_BYTES) throw new RuntimeException("E-invoice XML exceeds the 5 MB limit");
        String filename = file.getOriginalFilename();
        if (filename == null || !filename.toLowerCase().endsWith(".xml")) {
            throw new RuntimeException("E-invoice import accepts XML files only");
        }
    }
}
