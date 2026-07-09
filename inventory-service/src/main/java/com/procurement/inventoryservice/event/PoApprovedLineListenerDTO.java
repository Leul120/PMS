package com.procurement.inventoryservice.event;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Mirrors {@code POLineEvent} published by procurement-service inside
 * {@code po.approved}. Field names match exactly so Jackson can bind the
 * inbound {@code Map<String,Object>} payload directly.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class PoApprovedLineListenerDTO {
    private String itemCode;
    private String itemName;
    private Integer quantity;
    private String unit;
    private Object unitPrice;
    private String category;
}
