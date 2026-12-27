package com.procurement.deliveryinvoiceservice.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;
import java.math.BigDecimal;

@Data
public class InvoiceControlPolicyRequest {
    @NotNull @Positive private BigDecimal unusuallyHighAmount;
    @NotNull @Positive private Integer similarInvoiceWindowDays;
    @NotNull @Positive private Integer splitInvoiceWindowDays;
    @NotNull private Boolean requireSeparateSubmitterApprover;
    @NotNull private Boolean enforceOpenAccountingPeriod;
    private String defaultApproverRole;
    private String highValueApproverRole;
}
