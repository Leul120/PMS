package com.procurement.inventoryservice.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

@Data
public class ReturnRequest {
    private Long locationId;
    /** PO | DELIVERY | MANUAL */
    private String referenceType;
    private Long referenceId;
    private String reasonCode;
    private String notes;

    @NotEmpty
    @Valid
    private List<ReturnLineRequest> lines;

    @Data
    public static class ReturnLineRequest {
        @NotBlank
        private String itemCode;

        @NotNull
        @Min(1)
        private Integer quantity;

        private String lotNumber;
        private String serialNumber;
    }
}
