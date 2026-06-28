package com.procurement.deliveryinvoiceservice.dto;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class MatchToleranceRequest {
    private BigDecimal quantityTolerancePercent;
    private BigDecimal priceTolerancePercent;
    private BigDecimal amountTolerancePercent;
}
