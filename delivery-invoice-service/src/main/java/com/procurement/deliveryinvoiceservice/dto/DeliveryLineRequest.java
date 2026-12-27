package com.procurement.deliveryinvoiceservice.dto;

import lombok.Data;

@Data
public class DeliveryLineRequest {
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
    private String rejectionReason;
    private String serialNumbers;
    private java.time.LocalDate expiryDate;
}
