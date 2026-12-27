package com.procurement.deliveryinvoiceservice.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalDate;
import java.util.List;

@Data
public class CreatePaymentBatchRequest {
    @NotEmpty
    private List<Long> invoiceIds;
    @NotNull
    private LocalDate scheduledPaymentDate;
    private String notes;
}
