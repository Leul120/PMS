package com.procurement.procurementservice.workflow;

import java.util.Map;
import java.util.Set;

public final class RequisitionStatus {
    public static final String DRAFT = "DRAFT";
    public static final String PENDING_APPROVAL = "PENDING_APPROVAL";
    public static final String APPROVED = "APPROVED";
    public static final String REJECTED = "REJECTED";
    public static final String CANCELLED = "CANCELLED";
    /** Approved and consumed by a purchase order. */
    public static final String CONVERTED_TO_PO = "CONVERTED_TO_PO";

    private static final Map<String, Set<String>> TRANSITIONS = Map.of(
        DRAFT, Set.of(PENDING_APPROVAL, CANCELLED),
        PENDING_APPROVAL, Set.of(APPROVED, REJECTED, CANCELLED),
        APPROVED, Set.of(CONVERTED_TO_PO, CANCELLED),
        REJECTED, Set.of(DRAFT),
        CANCELLED, Set.of(),
        CONVERTED_TO_PO, Set.of()
    );

    private RequisitionStatus() {}

    public static void validateTransition(String from, String to) {
        if (from == null || to == null) {
            throw new RuntimeException("Invalid requisition status transition: null status");
        }
        if (from.equals(to)) return;
        Set<String> allowed = TRANSITIONS.get(from);
        if (allowed == null || !allowed.contains(to)) {
            throw new RuntimeException("Invalid requisition status transition: " + from + " → " + to);
        }
    }
}
