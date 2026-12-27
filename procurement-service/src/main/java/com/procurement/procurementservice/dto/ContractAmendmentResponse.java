package com.procurement.procurementservice.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ContractAmendmentResponse {
    private Long id;
    private Long contractId;
    private Integer amendmentVersion;
    private String reason;
    private String snapshotJson;
    private Long amendedBy;
    private LocalDateTime amendedAt;
}
