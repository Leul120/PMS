package com.procurement.deliveryinvoiceservice.service;

import com.procurement.deliveryinvoiceservice.dto.EInvoiceDraftResponse;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EInvoiceServiceTest {
    private final EInvoiceService service = new EInvoiceService();

    @Test
    void parsesUblHeaderTotalsAndLines() {
        String xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <Invoice xmlns="urn:oasis:names:specification:ubl:schema:xsd:Invoice-2"
                     xmlns:cac="urn:oasis:names:specification:ubl:schema:xsd:CommonAggregateComponents-2"
                     xmlns:cbc="urn:oasis:names:specification:ubl:schema:xsd:CommonBasicComponents-2">
              <cbc:ID>SUP-INV-2042</cbc:ID>
              <cbc:IssueDate>2026-07-20</cbc:IssueDate>
              <cbc:DueDate>2026-08-20</cbc:DueDate>
              <cbc:DocumentCurrencyCode>ETB</cbc:DocumentCurrencyCode>
              <cac:OrderReference><cbc:ID>PO-1042</cbc:ID></cac:OrderReference>
              <cac:InvoiceLine>
                <cbc:ID>1</cbc:ID>
                <cbc:InvoicedQuantity>2</cbc:InvoicedQuantity>
                <cbc:LineExtensionAmount>200.00</cbc:LineExtensionAmount>
                <cac:TaxTotal><cbc:TaxAmount>30.00</cbc:TaxAmount></cac:TaxTotal>
                <cac:Item>
                  <cbc:Name>Office chair</cbc:Name>
                  <cac:SellersItemIdentification><cbc:ID>CHAIR-01</cbc:ID></cac:SellersItemIdentification>
                </cac:Item>
                <cac:Price><cbc:PriceAmount>100.00</cbc:PriceAmount></cac:Price>
              </cac:InvoiceLine>
              <cac:LegalMonetaryTotal><cbc:PayableAmount>230.00</cbc:PayableAmount></cac:LegalMonetaryTotal>
            </Invoice>
            """;

        EInvoiceDraftResponse draft = service.parse(xmlFile(xml));

        assertEquals("UBL", draft.getDetectedStandard());
        assertEquals("SUP-INV-2042", draft.getVendorInvoiceNumber());
        assertEquals("PO-1042", draft.getPurchaseOrderReference());
        assertEquals("ETB", draft.getCurrency());
        assertEquals(new BigDecimal("230.00"), draft.getInvoiceAmount());
        assertEquals(1, draft.getLines().size());
        assertEquals("CHAIR-01", draft.getLines().getFirst().getItemCode());
        assertEquals(new BigDecimal("30.00"), draft.getLines().getFirst().getTaxAmount());
        assertTrue(draft.getValidationWarnings().isEmpty());
    }

    @Test
    void rejectsXmlWithDoctypeToPreventExternalEntityExpansion() {
        String xml = """
            <?xml version="1.0"?>
            <!DOCTYPE Invoice [<!ENTITY xxe SYSTEM "file:///etc/passwd">]>
            <Invoice><ID>&xxe;</ID></Invoice>
            """;

        RuntimeException error = assertThrows(RuntimeException.class, () -> service.parse(xmlFile(xml)));
        assertTrue(error.getMessage().contains("could not be parsed"));
    }

    private MockMultipartFile xmlFile(String xml) {
        return new MockMultipartFile("file", "invoice.xml", "application/xml", xml.getBytes());
    }
}
