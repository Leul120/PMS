package com.procurement.inventoryservice.dto;

import lombok.Data;

@Data
public class ReplenishmentApproveRequest {
    /** When set, suggestion moves to ORDERED and stores this requisition id. */
    private Long requisitionId;
}
