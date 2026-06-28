package com.procurement.deliveryinvoiceservice.event;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class DeliveryLineEvent {
    private String itemCode;
    private String itemName;
    private Integer quantityOrdered;
    private Integer quantityDelivered;
    private String unit;
    private String lotNumber;
    private Long locationId;
}
