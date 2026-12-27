package com.procurement.deliveryinvoiceservice.workflow;

import java.util.Map;
import java.util.Set;

public final class InvoiceStatus {
    public static final String PENDING = "Pending";
    public static final String PENDING_APPROVAL = "Pending Approval";
    public static final String APPROVED = "Approved";
    public static final String DISPUTED = "Disputed";
    public static final String AWAITING_CORRECTION = "Awaiting Correction";
    public static final String REJECTED = "Rejected";
    public static final String PARTIALLY_PAID = "Partially Paid";
    public static final String PAID = "Paid";

    private static final Map<String, Set<String>> TRANSITIONS = Map.of(
        PENDING, Set.of(PENDING_APPROVAL, APPROVED, DISPUTED, REJECTED),
        PENDING_APPROVAL, Set.of(APPROVED, DISPUTED, REJECTED),
        APPROVED, Set.of(PARTIALLY_PAID, PAID, DISPUTED),
        PARTIALLY_PAID, Set.of(PARTIALLY_PAID, PAID),
        DISPUTED, Set.of(APPROVED, REJECTED, AWAITING_CORRECTION),
        AWAITING_CORRECTION, Set.of(PENDING),
        REJECTED, Set.of(),
        PAID, Set.of()
    );

    private InvoiceStatus() {}

    public static void validateTransition(String from, String to) {
        if (from == null || to == null) {
            throw new RuntimeException("Invalid invoice status transition: null status");
        }
        if (from.equals(to)) return;
        Set<String> allowed = TRANSITIONS.get(from);
        if (allowed == null || !allowed.contains(to)) {
            throw new RuntimeException("Invalid invoice status transition: " + from + " → " + to);
        }
    }

    public static boolean canRecordPayment(String status) {
        return APPROVED.equals(status) || PARTIALLY_PAID.equals(status);
    }
}
