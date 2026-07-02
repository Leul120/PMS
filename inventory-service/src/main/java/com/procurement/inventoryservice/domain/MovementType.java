package com.procurement.inventoryservice.domain;

public enum MovementType {
    RECEIPT, ISSUE, ADJUSTMENT, RESERVE, RELEASE,
    TRANSFER_IN, TRANSFER_OUT, CYCLE_COUNT, PUTAWAY, PICK, RETURN
}
