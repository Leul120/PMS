package com.procurement.deliveryinvoiceservice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;

@Data
public class DeliveryReturnRequest {
    @NotNull private Long deliveryLineId;
    @NotNull @Positive private Integer quantity;
    @NotBlank private String reason;
    private String rmaNumber;
    private String replacementReference;
}
