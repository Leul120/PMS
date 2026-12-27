package com.procurement.procurementservice.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Data
public class PurchaseOrderRequest {
    /** Required for RFQ-sourced POs. Omit when {@code contractId} is set. */
    private Long rfqId;

    /** Required for contract release / direct POs. Mutually exclusive with rfq-gated create. */
    private Long contractId;

    @NotNull
    private Long vendorId;

    @NotNull
    @Positive
    private BigDecimal totalAmount;

    private LocalDate expectedDeliveryDate;

    private Long bidId;

    private Long requisitionId;

    private String department;

    private String costCenter;

    private String glAccount;

    private String currency;

    /** Optional explicit line items. If omitted and requisitionId is set, lines are copied from the requisition. */
    private List<PurchaseOrderLineRequest> lines;
}
