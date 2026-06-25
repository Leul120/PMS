package com.procurement.procurementservice.event;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class POLineEvent {
    private String itemCode;
    private String itemName;
    private Integer quantity;
    private String unit;
    private BigDecimal unitPrice;
    private String category;
}
