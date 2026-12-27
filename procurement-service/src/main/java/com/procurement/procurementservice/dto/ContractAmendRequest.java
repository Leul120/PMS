package com.procurement.procurementservice.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Data
public class ContractAmendRequest {
    @NotBlank
    private String reason;

    private String title;

    private LocalDate startDate;

    private LocalDate endDate;

    /** Used when the contract has no catalog lines. */
    private BigDecimal totalValue;

    private String currency;

    private String costCenter;

    private String glAccount;

    private String notes;

    @Valid
    private List<ContractLineRequest> lines;
}
