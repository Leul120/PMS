package com.procurement.deliveryinvoiceservice.dto;

import lombok.Data;

@Data
public class DeliveryLineRequest {
    private String itemCode;

    private String itemName;

    private Integer quantityOrdered;

    private Integer quantityDelivered;

    private String unit;

    private String lotNumber;

    private Long locationId;
}
