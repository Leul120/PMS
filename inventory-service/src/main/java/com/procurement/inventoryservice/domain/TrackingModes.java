package com.procurement.inventoryservice.domain;

/**
 * Normalized tracking-mode helpers. Item.trackingMode is stored as a free string.
 */
public final class TrackingModes {
    private TrackingModes() {}

    public static String normalize(String mode) {
        return mode == null || mode.isBlank() ? TrackingMode.NONE.name() : mode.trim().toUpperCase();
    }

    public static boolean isLot(String mode) {
        String m = normalize(mode);
        return TrackingMode.LOT.name().equals(m) || TrackingMode.BATCH.name().equals(m);
    }

    public static boolean isSerial(String mode) {
        return TrackingMode.SERIAL.name().equals(normalize(mode));
    }

    public static boolean isTracked(String mode) {
        return isLot(mode) || isSerial(mode);
    }
}
