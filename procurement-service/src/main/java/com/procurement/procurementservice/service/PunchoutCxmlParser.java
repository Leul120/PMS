package com.procurement.procurementservice.service;

import com.procurement.procurementservice.dto.PunchoutOrderMessageRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Minimal cXML PunchOutOrderMessage extractor — not a full schema validator.
 */
@Component
@Slf4j
public class PunchoutCxmlParser {

    public PunchoutOrderMessageRequest parse(String xml) {
        if (xml == null || xml.isBlank()) {
            throw new RuntimeException("Empty cXML body");
        }
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setExpandEntityReferences(false);
            Document doc = factory.newDocumentBuilder()
                .parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));

            PunchoutOrderMessageRequest req = new PunchoutOrderMessageRequest();
            req.setBuyerCookie(firstText(doc, "BuyerCookie"));
            // Session token: prefer Extrinsic[@name=SessionToken], else BuyerCookie
            String token = firstExtrinsic(doc, "SessionToken");
            if (token == null || token.isBlank()) {
                token = req.getBuyerCookie();
            }
            req.setSessionToken(token);

            String currency = null;
            List<PunchoutOrderMessageRequest.Line> lines = new ArrayList<>();
            NodeList items = doc.getElementsByTagName("ItemIn");
            for (int i = 0; i < items.getLength(); i++) {
                Element item = (Element) items.item(i);
                PunchoutOrderMessageRequest.Line line = new PunchoutOrderMessageRequest.Line();
                String qty = item.getAttribute("quantity");
                line.setQuantity(qty != null && !qty.isBlank() ? Integer.parseInt(qty) : 1);
                line.setSupplierPartId(childText(item, "SupplierPartID"));
                line.setDescription(childText(item, "Description"));
                line.setItemName(line.getDescription());
                line.setUnit(childText(item, "UnitOfMeasure"));
                if (line.getUnit() == null || line.getUnit().isBlank()) line.setUnit("EA");
                String money = childText(item, "Money");
                if (money != null && !money.isBlank()) {
                    line.setUnitPrice(new BigDecimal(money.trim()));
                }
                Element moneyEl = firstChild(item, "Money");
                if (moneyEl != null && moneyEl.hasAttribute("currency")) {
                    currency = moneyEl.getAttribute("currency");
                }
                lines.add(line);
            }
            if (lines.isEmpty()) {
                throw new RuntimeException("cXML contained no ItemIn lines");
            }
            req.setLines(lines);
            req.setCurrency(currency);
            if (req.getSessionToken() == null || req.getSessionToken().isBlank()) {
                throw new RuntimeException("cXML missing SessionToken / BuyerCookie");
            }
            return req;
        } catch (RuntimeException e) {
            throw e;
        } catch (Exception e) {
            log.warn("cXML parse failed: {}", e.getMessage());
            throw new RuntimeException("Invalid cXML PunchOutOrderMessage: " + e.getMessage());
        }
    }

    private static String firstText(Document doc, String tag) {
        NodeList list = doc.getElementsByTagName(tag);
        if (list.getLength() == 0) return null;
        return list.item(0).getTextContent() != null ? list.item(0).getTextContent().trim() : null;
    }

    private static String firstExtrinsic(Document doc, String name) {
        NodeList list = doc.getElementsByTagName("Extrinsic");
        for (int i = 0; i < list.getLength(); i++) {
            Element el = (Element) list.item(i);
            if (name.equalsIgnoreCase(el.getAttribute("name"))) {
                return el.getTextContent() != null ? el.getTextContent().trim() : null;
            }
        }
        return null;
    }

    private static String childText(Element parent, String tag) {
        Element child = firstChild(parent, tag);
        if (child == null) return null;
        return child.getTextContent() != null ? child.getTextContent().trim() : null;
    }

    private static Element firstChild(Element parent, String tag) {
        NodeList list = parent.getElementsByTagName(tag);
        if (list.getLength() == 0) return null;
        return (Element) list.item(0);
    }
}
