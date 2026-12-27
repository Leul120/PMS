package com.procurement.authservice.domain;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Canonical permission keys used across ProcurePro services and the frontend. */
public final class PermissionCatalog {

    private PermissionCatalog() {}

    public static final List<String> ALL = List.of(
        "vendors:read", "vendors:create", "vendors:update", "vendors:verify", "vendors:delete",
        "rfq:read", "rfq:create", "rfq:update", "rfq:close", "rfq:cancel",
        "bids:read", "bids:submit", "bids:evaluate",
        "po:read", "po:create", "po:approve", "po:reject", "po:acknowledge", "po:change-order",
        "requisitions:create", "requisitions:approve", "requisitions:split",
        "deliveries:read", "deliveries:update",
        "invoices:read", "invoices:create", "invoices:dispute", "invoices:approve", "invoices:mark-paid", "payments:manage",
        "disputes:resolve", "three-way-match:validate",
        "scoring:read", "scoring:calculate",
        "inventory:read", "inventory:update", "inventory:adjust", "inventory:approve",
        "users:read", "users:create", "users:update", "users:delete",
        "analytics:read", "reports:view",
        "audit:read", "compliance:view",
        "settings:read", "settings:update",
        "workflows:read", "workflows:manage",
        "contracts:read", "contracts:manage",
        "budgets:read", "budgets:manage",
        "policies:read", "policies:manage",
        "attachments:manage",
        "integrations:read", "integrations:manage"
    );

    private static final List<String> VENDOR_BASE = List.of(
        "vendors:read",
        "rfq:read",
        "bids:read", "bids:submit",
        "po:read", "po:acknowledge",
        "deliveries:read", "deliveries:update",
        "invoices:read", "invoices:create", "invoices:dispute",
        "scoring:read"
    );

    private static final Map<String, List<String>> DEFAULTS = Map.ofEntries(
        Map.entry("ADMIN", List.copyOf(ALL)),
        Map.entry("OFFICER", List.of(
            "vendors:read", "vendors:create", "vendors:update", "vendors:verify",
            "rfq:read", "rfq:create", "rfq:update", "rfq:close", "rfq:cancel",
            "bids:read", "bids:evaluate",
            "po:read", "po:create", "po:change-order",
            "requisitions:create", "requisitions:split",
            "deliveries:read", "deliveries:update",
            "invoices:read", "invoices:create", "invoices:dispute", "invoices:approve", "invoices:mark-paid", "payments:manage",
            "disputes:resolve", "three-way-match:validate",
            "scoring:read", "scoring:calculate",
            "inventory:read", "inventory:update", "inventory:adjust",
            "analytics:read", "reports:view",
            "users:read",
            "workflows:read",
            "contracts:read", "contracts:manage",
            "budgets:read", "budgets:manage",
            "policies:read", "attachments:manage",
            "integrations:read"
        )),
        Map.entry("MANAGER", List.of(
            "vendors:read", "rfq:read", "bids:read",
            "po:read", "po:approve", "po:reject", "po:change-order",
            "requisitions:create", "requisitions:approve",
            "deliveries:read", "invoices:read", "invoices:approve", "invoices:mark-paid", "payments:manage",
            "scoring:read", "inventory:read", "inventory:approve",
            "analytics:read", "reports:view",
            "users:read",
            "workflows:read",
            "budgets:read",
            "policies:read", "attachments:manage"
        )),
        Map.entry("DIRECTOR", List.of(
            "vendors:read", "rfq:read", "bids:read",
            "po:read", "po:approve", "po:reject", "po:change-order",
            "requisitions:create", "requisitions:approve",
            "deliveries:read", "invoices:read",
            "scoring:read", "inventory:read", "inventory:approve",
            "analytics:read", "reports:view",
            "users:read", "settings:read", "settings:update",
            "workflows:read", "workflows:manage",
            "contracts:read", "contracts:manage",
            "budgets:read", "budgets:manage",
            "policies:read", "policies:manage",
            "attachments:manage",
            "integrations:read", "integrations:manage"
        )),
        Map.entry("AUDITOR", List.of(
            "vendors:read", "rfq:read", "bids:read", "po:read",
            "deliveries:read", "invoices:read", "scoring:read", "inventory:read",
            "users:read", "audit:read", "compliance:view",
            "analytics:read", "reports:view",
            "workflows:read"
        )),
        Map.entry("REQUESTER", List.of(
            "requisitions:create", "rfq:read", "po:read",
            "deliveries:read", "invoices:read"
        )),
        Map.entry("VENDOR", VENDOR_BASE),
        Map.entry("VENDOR_ADMIN", List.of(
            "vendors:read", "vendors:update",
            "rfq:read", "bids:read", "bids:submit",
            "po:read", "po:acknowledge",
            "deliveries:read", "deliveries:update",
            "invoices:read", "invoices:create", "invoices:dispute",
            "scoring:read",
            "users:read", "users:create"
        )),
        Map.entry("VENDOR_SALES", List.of(
            "vendors:read", "rfq:read", "bids:read", "bids:submit",
            "po:read", "po:acknowledge", "deliveries:read", "invoices:read", "scoring:read"
        )),
        Map.entry("VENDOR_FINANCE", List.of(
            "vendors:read", "rfq:read", "bids:read", "po:read", "po:acknowledge",
            "deliveries:read", "deliveries:update",
            "invoices:read", "invoices:create", "invoices:dispute",
            "scoring:read"
        )),
        Map.entry("VENDOR_LOGISTICS", List.of(
            "vendors:read", "rfq:read", "bids:read", "po:read", "po:acknowledge",
            "deliveries:read", "deliveries:update", "scoring:read"
        )),
        Map.entry("SUPER_ADMIN", ALL)
    );

    public static List<String> defaultForRole(String roleName) {
        if (roleName == null) return List.of();
        return DEFAULTS.getOrDefault(roleName.toUpperCase(), List.of());
    }

    public static Map<String, List<String>> allDefaults() {
        Map<String, List<String>> copy = new LinkedHashMap<>();
        DEFAULTS.forEach(copy::put);
        return copy;
    }

    public static void validateKeys(List<String> permissions) {
        Set<String> allowed = Set.copyOf(ALL);
        for (String p : permissions) {
            if (!allowed.contains(p)) {
                throw new IllegalArgumentException("Unknown permission: " + p);
            }
        }
    }
}
