package com.procurement.deliveryinvoiceservice.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;
import java.time.LocalDate;

@Data
public class InvoiceDelegationRequest {
    @NotNull private Long delegatorId;
    @NotNull private Long delegateId;
    @NotNull private LocalDate startDate;
    @NotNull private LocalDate endDate;
    private String reason;
}
