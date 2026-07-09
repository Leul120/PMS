package com.procurement.rfqbiddingservice.domain;

/** Sourcing event kinds stored on RFQ.sourcingType. */
public final class SourcingType {
    public static final String RFQ = "RFQ";
    public static final String RFI = "RFI";
    public static final String RFP = "RFP";

    private SourcingType() {}

    public static String normalize(String value) {
        if (value == null || value.isBlank()) return RFQ;
        String v = value.trim().toUpperCase();
        if (RFI.equals(v) || RFP.equals(v) || RFQ.equals(v)) return v;
        throw new RuntimeException("Invalid sourcingType '" + value + "'. Allowed: RFQ, RFI, RFP");
    }

    public static boolean isInfoOnly(String value) {
        return RFI.equals(normalize(value));
    }
}
