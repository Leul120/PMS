package com.procurement.procurementservice.domain;

/** Lifecycle of a supplier commercial agreement used for release / direct POs. */
public final class ContractStatus {
    public static final String DRAFT = "DRAFT";
    public static final String ACTIVE = "ACTIVE";
    public static final String EXPIRED = "EXPIRED";
    public static final String CANCELLED = "CANCELLED";

    private ContractStatus() {}
}
