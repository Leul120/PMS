package com.procurement.authservice.service;

import com.procurement.authservice.domain.OperatingContext;
import com.procurement.authservice.domain.OrganizationType;
import com.procurement.authservice.domain.PermissionCatalog;
import com.procurement.authservice.domain.RoleFamily;
import com.procurement.authservice.entity.Role;
import com.procurement.authservice.entity.Tenant;
import com.procurement.authservice.entity.User;
import com.procurement.authservice.repository.RoleRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Service
@RequiredArgsConstructor
public class OperatingContextService {

    private final RoleRepository roleRepository;

    public boolean isVendorRole(Role role) {
        if (role == null) return false;
        if (role.getRoleFamily() != null) {
            return role.getRoleFamily() == RoleFamily.VENDOR;
        }
        return isVendorRoleName(role.getRoleName());
    }

    public boolean isBuyerRole(Role role) {
        if (role == null) return false;
        if (role.getRoleFamily() != null) {
            return role.getRoleFamily() == RoleFamily.BUYER
                || role.getRoleFamily() == RoleFamily.PLATFORM;
        }
        return isBuyerRoleName(role.getRoleName());
    }

    /** Fallback when only a role name is available (e.g. JWT claim without family). */
    public boolean isVendorRoleName(String roleName) {
        if (roleName == null || roleName.isBlank()) return false;
        String r = roleName.toUpperCase(Locale.ROOT);
        return r.equals("VENDOR") || r.startsWith("VENDOR_");
    }

    public boolean isBuyerRoleName(String roleName) {
        if (roleName == null || roleName.isBlank()) return false;
        String r = roleName.toUpperCase(Locale.ROOT);
        if ("SUPER_ADMIN".equals(r)) return true;
        return !isVendorRoleName(r);
    }

    /** @deprecated Prefer {@link #isVendorRole(Role)} */
    public boolean isVendorRole(String roleName) {
        return isVendorRoleName(roleName);
    }

    /** @deprecated Prefer {@link #isBuyerRole(Role)} */
    public boolean isBuyerRole(String roleName) {
        return isBuyerRoleName(roleName);
    }

    /**
     * Default supplier-company owner role for self-registration.
     * Prefers a VENDOR-family role with users:create (or legacy MANAGE_TEAM),
     * else any ADMIN-named vendor role, else the first vendor-family role.
     */
    public Role resolveDefaultVendorOwnerRole() {
        List<Role> vendorRoles = roleRepository.findByRoleFamilyOrderByRoleNameAsc(RoleFamily.VENDOR);
        if (vendorRoles.isEmpty()) {
            return roleRepository.findByRoleName("VENDOR_ADMIN")
                .orElseThrow(() -> new RuntimeException(
                    "No vendor-family role configured. Create one under Roles & Permissions (family=VENDOR)."));
        }
        for (Role r : vendorRoles) {
            List<String> defaults = PermissionCatalog.defaultForRole(r.getRoleName());
            if (defaults.contains("users:create")) return r;
            String legacy = r.getPermissions() != null ? r.getPermissions() : "";
            if (legacy.contains("MANAGE_TEAM") || legacy.contains("users:create")) return r;
        }
        return vendorRoles.stream()
            .filter(r -> r.getRoleName() != null && r.getRoleName().toUpperCase(Locale.ROOT).contains("ADMIN"))
            .findFirst()
            .orElse(vendorRoles.get(0));
    }

    public OrganizationType resolveOrganizationType(Tenant tenant) {
        if (tenant.getOrganizationType() != null) {
            return tenant.getOrganizationType();
        }
        return OrganizationType.BUYER;
    }

    public boolean canUseProcurement(User user, Tenant tenant) {
        OrganizationType org = resolveOrganizationType(tenant);
        if (org == OrganizationType.SUPPLIER) {
            return false;
        }
        return isBuyerRole(user.getRole());
    }

    public boolean canUseSales(User user, Tenant tenant) {
        OrganizationType org = resolveOrganizationType(tenant);
        if (isVendorRole(user.getRole())) {
            return true;
        }
        if (user.getSupplierRole() != null) {
            return org == OrganizationType.BOTH || org == OrganizationType.SUPPLIER;
        }
        return org == OrganizationType.SUPPLIER;
    }

    public List<String> availableContexts(User user, Tenant tenant) {
        List<String> contexts = new ArrayList<>();
        if (canUseProcurement(user, tenant)) {
            contexts.add(OperatingContext.PROCUREMENT.name());
        }
        if (canUseSales(user, tenant)) {
            contexts.add(OperatingContext.SALES.name());
        }
        return contexts;
    }

    public String defaultContext(User user, Tenant tenant) {
        List<String> available = availableContexts(user, tenant);
        if (available.isEmpty()) {
            throw new IllegalStateException("User has no operating context for this organisation");
        }
        if (available.contains(OperatingContext.PROCUREMENT.name())
            && isBuyerRole(user.getRole())) {
            return OperatingContext.PROCUREMENT.name();
        }
        return available.get(0);
    }

    public void validateContext(User user, Tenant tenant, String contextRaw) {
        OperatingContext context;
        try {
            context = OperatingContext.valueOf(contextRaw.toUpperCase());
        } catch (Exception e) {
            throw new IllegalArgumentException("Invalid context: " + contextRaw);
        }
        List<String> available = availableContexts(user, tenant);
        if (!available.contains(context.name())) {
            throw new IllegalArgumentException(
                "Context " + context + " is not available for this user in organisation " + tenant.getDomain());
        }
    }

    public Role resolveEffectiveRole(User user, String contextRaw) {
        OperatingContext context = OperatingContext.valueOf(contextRaw.toUpperCase());
        if (context == OperatingContext.SALES) {
            if (user.getSupplierRole() != null) {
                return user.getSupplierRole();
            }
            if (isVendorRole(user.getRole())) {
                return user.getRole();
            }
            throw new IllegalStateException("No supplier role assigned for Sales context");
        }
        if (isBuyerRole(user.getRole())) {
            return user.getRole();
        }
        throw new IllegalStateException("No procurement role for Procurement context");
    }
}
