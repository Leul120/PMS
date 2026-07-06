package com.procurement.inventoryservice.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

@Data
public class WaveRequest {
    private Long fromLocationId;
    private String notes;

    @NotEmpty
    @Valid
    private List<WaveLineRequest> lines;

    @Data
    public static class WaveLineRequest {
        @NotBlank
        private String itemCode;

        @NotNull
        @Min(1)
        private Integer quantity;

        private Long locationId;
    }
}
