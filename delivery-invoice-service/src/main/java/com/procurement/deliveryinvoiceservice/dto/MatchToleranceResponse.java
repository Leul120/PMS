package com.procurement.deliveryinvoiceservice.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MatchToleranceResponse {
    private Long tenantId;
    private BigDecimal quantityTolerancePercent;
    private BigDecimal priceTolerancePercent;
    private BigDecimal amountTolerancePercent;
}
