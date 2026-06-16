package com.procurement.authservice.domain;

/**
 * Classifies a role for dual-context (procurement vs sales) routing.
 * Custom roles should set this explicitly; name prefixes are only a fallback.
 */
public enum RoleFamily {
    BUYER,
    VENDOR,
    PLATFORM
}
