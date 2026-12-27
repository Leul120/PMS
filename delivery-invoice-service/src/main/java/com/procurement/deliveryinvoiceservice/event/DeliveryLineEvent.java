package com.procurement.deliveryinvoiceservice.event;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class DeliveryLineEvent {
    private Long poLineId;
    private String itemCode;
    private String itemName;
    private Integer quantityOrdered;
    private Integer quantityDelivered;
    private String unit;
    private String lotNumber;
    private Long locationId;
    private String acceptanceStatus;
    private Integer quantityAccepted;
    private Integer quantityRejected;
    private String serialNumbers;
    private java.time.LocalDate expiryDate;
}
