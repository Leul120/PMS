package com.procurement.procurementservice.service;

import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import com.procurement.procurementservice.entity.ApprovalHistory;
import com.procurement.procurementservice.entity.PurchaseOrder;
import com.procurement.procurementservice.entity.PurchaseOrderLine;
import com.procurement.procurementservice.infrastructure.client.VendorClient;
import com.procurement.procurementservice.repository.ApprovalHistoryRepository;
import com.procurement.procurementservice.repository.PurchaseOrderRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Service
@RequiredArgsConstructor
public class PurchaseOrderPdfService {

    private final PurchaseOrderRepository poRepository;
    private final ApprovalHistoryRepository approvalHistoryRepository;
    private final VendorClient vendorClient;

    @Transactional(readOnly = true)
    public byte[] generatePdf(Long poId) {
        PurchaseOrder po = poRepository.findById(poId)
            .orElseThrow(() -> new RuntimeException("Purchase order not found: " + poId));
        String vendorName = vendorClient.getVendorName(po.getVendorId());
        String poNumber = "PO-" + String.format("%06d", po.getPoId());

        try {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            Document document = new Document(PageSize.A4, 40, 40, 48, 40);
            PdfWriter.getInstance(document, baos);
            document.open();

            Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16, Color.DARK_GRAY);
            Font headFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10, Color.BLACK);
            Font bodyFont = FontFactory.getFont(FontFactory.HELVETICA, 9, Color.BLACK);
            Font mutedFont = FontFactory.getFont(FontFactory.HELVETICA, 8, Color.GRAY);

            document.add(new Paragraph("ProcurePro", titleFont));
            document.add(new Paragraph("Purchase Order " + poNumber, headFont));
            document.add(new Paragraph(" ", bodyFont));

            PdfPTable meta = new PdfPTable(2);
            meta.setWidthPercentage(100);
            meta.setWidths(new float[]{1f, 2f});
            addMeta(meta, "Status", po.getStatus(), headFont, bodyFont);
            addMeta(meta, "Vendor", vendorName, headFont, bodyFont);
            addMeta(meta, "Issue date", po.getIssueDate() != null ? po.getIssueDate().toString() : "—", headFont, bodyFont);
            addMeta(meta, "Expected delivery",
                po.getExpectedDeliveryDate() != null ? po.getExpectedDeliveryDate().toString() : "—",
                headFont, bodyFont);
            addMeta(meta, "Currency", po.getCurrency() != null ? po.getCurrency() : "USD", headFont, bodyFont);
            addMeta(meta, "Cost center", blank(po.getCostCenter()), headFont, bodyFont);
            addMeta(meta, "GL account", blank(po.getGlAccount()), headFont, bodyFont);
            if (po.getContractId() != null) {
                addMeta(meta, "Contract ID", String.valueOf(po.getContractId()), headFont, bodyFont);
            }
            if (po.getRfqId() != null) {
                addMeta(meta, "RFQ ID", String.valueOf(po.getRfqId()), headFont, bodyFont);
            }
            document.add(meta);
            document.add(new Paragraph(" ", bodyFont));

            PdfPTable lines = new PdfPTable(6);
            lines.setWidthPercentage(100);
            lines.setWidths(new float[]{0.6f, 1.4f, 2.2f, 0.8f, 0.8f, 1f});
            headerCell(lines, "#", headFont);
            headerCell(lines, "Code", headFont);
            headerCell(lines, "Item", headFont);
            headerCell(lines, "Qty", headFont);
            headerCell(lines, "Rcvd", headFont);
            headerCell(lines, "Ext.", headFont);

            List<PurchaseOrderLine> poLines = po.getLines() != null ? po.getLines() : List.of();
            BigDecimal total = BigDecimal.ZERO;
            int i = 1;
            for (PurchaseOrderLine line : poLines) {
                int qty = line.getQuantity() != null ? line.getQuantity() : 0;
                int rcvd = line.getReceivedQuantity() != null ? line.getReceivedQuantity() : 0;
                BigDecimal unit = line.getUnitPrice() != null ? line.getUnitPrice() : BigDecimal.ZERO;
                BigDecimal ext = unit.multiply(BigDecimal.valueOf(qty));
                total = total.add(ext);
                bodyCell(lines, String.valueOf(line.getLineNumber() != null ? line.getLineNumber() : i), bodyFont);
                bodyCell(lines, blank(line.getItemCode()), bodyFont);
                bodyCell(lines, blank(line.getItemName() != null ? line.getItemName() : line.getDescription()), bodyFont);
                bodyCell(lines, qty + (line.getUnit() != null ? " " + line.getUnit() : ""), bodyFont);
                bodyCell(lines, String.valueOf(rcvd), bodyFont);
                bodyCell(lines, ext.toPlainString(), bodyFont);
                i++;
            }
            document.add(lines);

            Paragraph totalPara = new Paragraph(
                "Total: " + (po.getCurrency() != null ? po.getCurrency() : "USD") + " "
                    + (po.getTotalAmount() != null ? po.getTotalAmount().toPlainString() : total.toPlainString()),
                headFont);
            totalPara.setAlignment(Element.ALIGN_RIGHT);
            totalPara.setSpacingBefore(10);
            document.add(totalPara);

            List<ApprovalHistory> history = approvalHistoryRepository
                .findByPurchaseOrderPoIdOrderByApprovedAtAsc(poId);
            if (!history.isEmpty()) {
                document.add(new Paragraph(" ", bodyFont));
                document.add(new Paragraph("Approval history", headFont));
                DateTimeFormatter fmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
                for (ApprovalHistory h : history) {
                    String when = h.getApprovedAt() != null ? h.getApprovedAt().format(fmt) : "—";
                    document.add(new Paragraph(
                        when + " · L" + h.getApprovalLevel() + " · "
                            + blank(h.getApproverRole()) + " · " + blank(h.getDecision())
                            + (h.getComments() != null && !h.getComments().isBlank()
                            ? " — " + h.getComments() : ""),
                        mutedFont));
                }
            }

            document.close();
            return baos.toByteArray();
        } catch (Exception e) {
            throw new RuntimeException("Failed to generate PO PDF: " + e.getMessage(), e);
        }
    }

    private static void addMeta(PdfPTable table, String label, String value, Font head, Font body) {
        PdfPCell l = new PdfPCell(new Phrase(label, head));
        l.setBorder(0);
        l.setPadding(3);
        table.addCell(l);
        PdfPCell v = new PdfPCell(new Phrase(value != null ? value : "—", body));
        v.setBorder(0);
        v.setPadding(3);
        table.addCell(v);
    }

    private static void headerCell(PdfPTable table, String text, Font font) {
        PdfPCell cell = new PdfPCell(new Phrase(text, font));
        cell.setBackgroundColor(new Color(240, 240, 240));
        cell.setPadding(5);
        table.addCell(cell);
    }

    private static void bodyCell(PdfPTable table, String text, Font font) {
        PdfPCell cell = new PdfPCell(new Phrase(text != null ? text : "", font));
        cell.setPadding(4);
        table.addCell(cell);
    }

    private static String blank(String s) {
        return s == null || s.isBlank() ? "—" : s;
    }
}
