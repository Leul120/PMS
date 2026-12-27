package com.procurement.deliveryinvoiceservice.dto;

import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Data
@Builder
public class EInvoiceDraftResponse {
    private String detectedStandard;
    private String sourceFilename;
    private String vendorInvoiceNumber;
    private String purchaseOrderReference;
    private LocalDate invoiceDate;
    private LocalDate dueDate;
    private String currency;
    private BigDecimal invoiceAmount;
    private List<Line> lines;
    private List<String> validationWarnings;

    @Data
    @Builder
    public static class Line {
        private String itemCode;
        private String description;
        private BigDecimal quantity;
        private BigDecimal unitPrice;
        private BigDecimal lineAmount;
        private BigDecimal taxAmount;
    }
}
