package com.procurement.inventoryservice.event;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Mirrors {@code DeliveryLineEvent} published by delivery-invoice-service inside
 * {@code delivery.completed}.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class DeliveryCompletedLineListenerDTO {
    private String itemCode;
    private String itemName;
    private Integer quantityOrdered;
    private Integer quantityDelivered;
    private String unit;
    private String lotNumber;
    private Long locationId;
}
