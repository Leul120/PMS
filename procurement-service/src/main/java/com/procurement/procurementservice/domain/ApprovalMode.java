package com.procurement.procurementservice.domain;

public final class ApprovalMode {
    /** Walk steps in order; each level must approve before advancing. */
    public static final String SEQUENTIAL = "SEQUENTIAL";
    /** Single approval by the highest matching amount tier. */
    public static final String TIER = "TIER";
    /** All applicable steps must approve; order does not matter. */
    public static final String PARALLEL = "PARALLEL";

    private ApprovalMode() {}

    public static String normalize(String mode) {
        if (mode == null || mode.isBlank()) return TIER;
        String m = mode.trim().toUpperCase();
        return switch (m) {
            case SEQUENTIAL -> SEQUENTIAL;
            case PARALLEL -> PARALLEL;
            default -> TIER;
        };
    }

    public static boolean isSequential(String mode) {
        return SEQUENTIAL.equals(normalize(mode));
    }

    public static boolean isParallel(String mode) {
        return PARALLEL.equals(normalize(mode));
    }

    public static boolean isTier(String mode) {
        return TIER.equals(normalize(mode));
    }

    public static String defaultForEntity(String entityType) {
        if (WorkflowEntityType.REQUISITION.equals(entityType)) {
            return SEQUENTIAL;
        }
        return TIER;
    }
}
