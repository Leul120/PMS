package com.procurement.procurementservice.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ContractResponse {
    private Long id;
    private String contractNumber;
    private Long vendorId;
    private String vendorName;
    private String title;
    private String status;
    private LocalDate startDate;
    private LocalDate endDate;
    private BigDecimal totalValue;
    private BigDecimal remainingValue;
    private String currency;
    private String costCenter;
    private String glAccount;
    private Long sourceRfqId;
    private String notes;
    private Integer amendmentVersion;
    private BigDecimal potentialSavings;
    private BigDecimal realizedSavings;
    private Long createdBy;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private List<ContractLineResponse> lines;
}
