package com.procurement.inventoryservice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Data
public class WarehouseReceiveRequest {
    @NotBlank
    private String itemCode;

    @NotNull
    @Positive
    private Integer quantity;

    /** Dock/staging location. Defaults to STAGING or MAIN. */
    private Long locationId;

    private String uom;
    private String lotNumber;
    private List<String> serialNumbers;
    private java.time.LocalDate expiryDate;
    private BigDecimal unitCost;
    private String notes;
    private String referenceType;
    private Long referenceId;

    /** When set, receive reconciles against this purchase-supply line (on-order). */
    private Long supplyLineId;

    /** Receive into quarantine (inspection) instead of ACTIVE / IN_STOCK. */
    private Boolean quarantine;
}
