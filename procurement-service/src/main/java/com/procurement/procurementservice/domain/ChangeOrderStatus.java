package com.procurement.procurementservice.domain;

public final class ChangeOrderStatus {
    public static final String DRAFT = "DRAFT";
    public static final String PENDING_APPROVAL = "PENDING_APPROVAL";
    public static final String APPROVED = "APPROVED";
    public static final String REJECTED = "REJECTED";
    public static final String APPLIED = "APPLIED";
    public static final String CANCELLED = "CANCELLED";

    private ChangeOrderStatus() {}
}
