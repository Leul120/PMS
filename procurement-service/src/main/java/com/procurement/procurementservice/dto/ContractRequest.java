package com.procurement.procurementservice.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Data
public class ContractRequest {
    @NotBlank
    private String title;

    @NotNull
    private Long vendorId;

    private String contractNumber;

    private String status;

    private LocalDate startDate;

    private LocalDate endDate;

    /** Optional when line items are provided (auto-summed). */
    @Positive
    private BigDecimal totalValue;

    private String currency;

    private String costCenter;

    private String glAccount;

    private Long sourceRfqId;

    private String notes;

    @Valid
    private List<ContractLineRequest> lines;
}
