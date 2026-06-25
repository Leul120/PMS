package com.procurement.procurementservice.workflow;

import java.util.Map;
import java.util.Set;

public final class PurchaseOrderStatus {
    public static final String DRAFT = "Draft";
    public static final String PENDING_APPROVAL = "Pending Approval";
    public static final String APPROVED = "Approved";
    public static final String REJECTED = "Rejected";
    /** Vendor confirmed the PO (after buyer approval). */
    public static final String ACKNOWLEDGED = "Acknowledged";
    /** Vendor-facing issued / in-transit state (replaces legacy "Dispatched"). */
    public static final String ISSUED = "Issued";
    /** At least one delivery received; open quantity remains. */
    public static final String PARTIALLY_RECEIVED = "Partially Received";
    public static final String DELIVERED = "Delivered";
    public static final String CLOSED = "Closed";
    public static final String CANCELLED = "Cancelled";

    private static final Map<String, Set<String>> TRANSITIONS = Map.ofEntries(
        Map.entry(DRAFT, Set.of(PENDING_APPROVAL, APPROVED, REJECTED, CANCELLED)),
        Map.entry(PENDING_APPROVAL, Set.of(APPROVED, REJECTED, CANCELLED)),
        Map.entry(APPROVED, Set.of(ACKNOWLEDGED, ISSUED, PARTIALLY_RECEIVED, DELIVERED, CLOSED, CANCELLED, REJECTED)),
        Map.entry(ACKNOWLEDGED, Set.of(ISSUED, PARTIALLY_RECEIVED, DELIVERED, CLOSED, CANCELLED)),
        Map.entry(ISSUED, Set.of(PARTIALLY_RECEIVED, DELIVERED, CLOSED, CANCELLED)),
        Map.entry(PARTIALLY_RECEIVED, Set.of(PARTIALLY_RECEIVED, DELIVERED, CLOSED, CANCELLED)),
        Map.entry(DELIVERED, Set.of(CLOSED)),
        Map.entry(REJECTED, Set.of()),
        Map.entry(CLOSED, Set.of()),
        Map.entry(CANCELLED, Set.of())
    );

    private PurchaseOrderStatus() {}

    public static String normalize(String status) {
        if (status == null) return null;
        if ("Dispatched".equalsIgnoreCase(status) || "DISPATCHED".equals(status)) {
            return ISSUED;
        }
        if ("PartiallyReceived".equalsIgnoreCase(status) || "PARTIALLY_RECEIVED".equals(status)) {
            return PARTIALLY_RECEIVED;
        }
        return status;
    }

    public static void validateTransition(String from, String to) {
        if (from == null || to == null) {
            throw new RuntimeException("Invalid PO status transition: null status");
        }
        String fromN = normalize(from);
        String toN = normalize(to);
        if (fromN.equals(toN)) return;
        Set<String> allowed = TRANSITIONS.get(fromN);
        if (allowed == null || !allowed.contains(toN)) {
            throw new RuntimeException("Invalid PO status transition: " + from + " → " + to);
        }
    }
}
