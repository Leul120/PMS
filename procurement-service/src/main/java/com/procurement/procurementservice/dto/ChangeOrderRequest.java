package com.procurement.procurementservice.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Data
public class ChangeOrderRequest {
    @NotBlank
    private String reason;

    private Long proposedVendorId;

    private BigDecimal proposedTotalAmount;

    private LocalDate proposedExpectedDeliveryDate;

    private String proposedCostCenter;

    private String proposedGlAccount;
}
