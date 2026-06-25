package com.procurement.procurementservice.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;

import java.util.List;

@Data
public class RequisitionSplitRequest {
    /** Optional RFQ/RFI id once created — can be linked later via confirm. */
    private Long rfqId;

    @NotEmpty
    @Valid
    private List<SplitLine> items;

    @Data
    public static class SplitLine {
        @NotNull
        private Long itemId;

        @NotNull
        @Positive
        private Integer quantity;
    }
}
