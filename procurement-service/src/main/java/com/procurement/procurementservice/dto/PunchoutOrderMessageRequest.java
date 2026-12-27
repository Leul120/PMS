package com.procurement.procurementservice.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Data
public class PunchoutOrderMessageRequest {
    @NotBlank
    private String sessionToken;

    private String buyerCookie;
    private String currency;

    @NotEmpty
    @Valid
    private List<Line> lines;

    @Data
    public static class Line {
        private String supplierPartId;
        private String itemName;
        private String description;
        private Integer quantity = 1;
        private String unit = "EA";
        private BigDecimal unitPrice;
        private Long inventoryItemId;
        private String category;
    }
}
