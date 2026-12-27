package com.procurement.deliveryinvoiceservice.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class DeliveryReturnStatusRequest {
    /** AUTHORIZE | SHIP | CONFIRM_VENDOR_RECEIPT | CANCEL */
    @NotBlank private String action;
}
