package com.procurement.deliveryinvoiceservice.event;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InvoicePaymentRecordedEvent {
    private Long tenantId;
    private Long invoiceId;
    private Long paymentId;
    private Long poId;
    private Long vendorId;
    private BigDecimal paymentAmount;
    private BigDecimal invoiceAmount;
    private BigDecimal amountPaid;
    private BigDecimal openBalance;
    private String method;
    private String reference;
    private String invoiceStatus;
    private Long recordedBy;
    private LocalDateTime paidAt;
}
