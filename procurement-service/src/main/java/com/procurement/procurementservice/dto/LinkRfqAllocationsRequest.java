package com.procurement.procurementservice.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

@Data
public class LinkRfqAllocationsRequest {
    @NotNull
    private Long rfqId;

    /** When set, only these allocation rows are linked; otherwise all unlinked allocations on the PR. */
    private List<Long> allocationIds;
}
