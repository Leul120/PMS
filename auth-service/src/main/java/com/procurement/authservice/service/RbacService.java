package com.procurement.authservice.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.procurement.authservice.domain.PermissionCatalog;
import com.procurement.authservice.domain.RoleFamily;
import com.procurement.authservice.dto.CreateRoleRequest;
import com.procurement.authservice.dto.RbacCatalogResponse;
import com.procurement.authservice.dto.RolePermissionsDto;
import com.procurement.authservice.dto.TenantRbacResponse;
import com.procurement.authservice.entity.Role;
import com.procurement.authservice.entity.TenantRolePermission;
import com.procurement.authservice.repository.RoleRepository;
import com.procurement.authservice.repository.TenantRolePermissionRepository;
import com.procurement.authservice.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class RbacService {

    /** Platform roles that cannot be deleted. */
    private static final Set<String> PROTECTED_ROLES = Set.of("SUPER_ADMIN");

    private final TenantRolePermissionRepository tenantRolePermissionRepository;
    private final RoleRepository roleRepository;
    private final UserRepository userRepository;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Transactional(readOnly = true)
    public RbacCatalogResponse getCatalog() {
        return RbacCatalogResponse.builder()
            .allPermissions(PermissionCatalog.ALL)
            .defaultRolePermissions(PermissionCatalog.allDefaults())
            .build();
    }

    /**
     * Effective permissions for a role in a tenant.
     * Tenant overrides win. Otherwise empty (no hardcoded seed defaults at runtime),
     * except SUPER_ADMIN always receives the full catalog.
     */
    @Transactional(readOnly = true)
    public List<String> effectivePermissions(Long tenantId, String roleName) {
        if (roleName == null || roleName.isBlank()) return List.of();
        String normalized = roleName.toUpperCase(Locale.ROOT);
        if ("SUPER_ADMIN".equals(normalized)) {
            return List.copyOf(PermissionCatalog.ALL);
        }
        return tenantRolePermissionRepository.findByTenantIdAndRoleName(tenantId, normalized)
            .map(trp -> parsePermissions(trp.getPermissionsJson()))
            .orElse(List.of());
    }

    @Transactional(readOnly = true)
    public boolean hasPermission(Long tenantId, String roleName, String permission) {
        return effectivePermissions(tenantId, roleName).contains(permission);
    }

    @Transactional(readOnly = true)
    public TenantRbacResponse listTenantRoles(Long tenantId) {
        List<RolePermissionsDto> roles = new ArrayList<>();
        List<Role> allRoles = roleRepository.findAll().stream()
            .sorted(Comparator.comparing(Role::getRoleName, String.CASE_INSENSITIVE_ORDER))
            .toList();

        for (Role role : allRoles) {
            if (role.getRoleName() == null) continue;
            String roleName = role.getRoleName().toUpperCase(Locale.ROOT);
            if ("SUPER_ADMIN".equals(roleName)) continue;

            var override = tenantRolePermissionRepository.findByTenantIdAndRoleName(tenantId, roleName);
            RolePermissionsDto dto = toDto(role, override.map(trp -> parsePermissions(trp.getPermissionsJson())).orElse(List.of()),
                override.isPresent());
            roles.add(dto);
        }
        TenantRbacResponse resp = new TenantRbacResponse();
        resp.setRoles(roles);
        return resp;
    }

    @Transactional
    public RolePermissionsDto createRole(Long tenantId, CreateRoleRequest request) {
        if (request.getRoleName() == null || request.getRoleName().isBlank()) {
            throw new IllegalArgumentException("roleName is required");
        }
        String normalized = normalizeRoleName(request.getRoleName());
        if (PROTECTED_ROLES.contains(normalized)) {
            throw new IllegalArgumentException("Cannot create protected role: " + normalized);
        }
        if (!normalized.matches("^[A-Z][A-Z0-9_]{1,62}$")) {
            throw new IllegalArgumentException(
                "Role name must be uppercase letters, numbers, underscores (e.g. PROCUREMENT_LEAD)");
        }
        if (roleRepository.existsByRoleNameIgnoreCase(normalized)) {
            throw new IllegalArgumentException("Role already exists: " + normalized);
        }

        List<String> permissions = request.getPermissions() != null
            ? request.getPermissions() : List.of();
        PermissionCatalog.validateKeys(permissions);
        List<String> distinct = permissions.stream().distinct().sorted().collect(Collectors.toList());

        Role role = new Role();
        role.setRoleId(roleRepository.findMaxRoleId() + 1);
        role.setRoleName(normalized);
        role.setPermissions(request.getDescription() != null ? request.getDescription() : "");
        role.setRoleFamily(resolveFamily(request.getRoleFamily(), normalized));
        roleRepository.save(role);

        saveTenantPermissions(tenantId, normalized, distinct);

        log.info("Created role {} ({}) for tenant {} with {} permissions",
            normalized, role.getRoleFamily(), tenantId, distinct.size());
        return toDto(role, distinct, true);
    }

    @Transactional
    public RolePermissionsDto updateRolePermissions(Long tenantId, String roleName, List<String> permissions) {
        String normalized = roleName.toUpperCase(Locale.ROOT);
        Role role = roleRepository.findByRoleName(normalized)
            .orElseThrow(() -> new IllegalArgumentException("Unknown role: " + roleName));
        if ("SUPER_ADMIN".equals(normalized)) {
            throw new IllegalArgumentException("SUPER_ADMIN permissions cannot be edited");
        }
        PermissionCatalog.validateKeys(permissions);
        List<String> distinct = permissions.stream().distinct().sorted().collect(Collectors.toList());
        saveTenantPermissions(tenantId, normalized, distinct);
        log.info("Updated RBAC for tenant {} role {} ({} permissions)", tenantId, normalized, distinct.size());
        return toDto(role, distinct, true);
    }

    @Transactional
    public RolePermissionsDto updateRoleFamilyForTenant(Long tenantId, String roleName, String familyRaw) {
        String normalized = roleName.toUpperCase(Locale.ROOT);
        if ("SUPER_ADMIN".equals(normalized)) {
            throw new IllegalArgumentException("SUPER_ADMIN family cannot be changed");
        }
        Role role = roleRepository.findByRoleName(normalized)
            .orElseThrow(() -> new IllegalArgumentException("Unknown role: " + roleName));
        RoleFamily family = parseFamily(familyRaw);
        if (family == RoleFamily.PLATFORM) {
            throw new IllegalArgumentException("PLATFORM family is reserved");
        }
        role.setRoleFamily(family);
        roleRepository.save(role);
        var override = tenantRolePermissionRepository.findByTenantIdAndRoleName(tenantId, normalized);
        List<String> perms = override.map(trp -> parsePermissions(trp.getPermissionsJson())).orElse(List.of());
        return toDto(role, perms, override.isPresent());
    }

    @Transactional
    public RolePermissionsDto clearRolePermissions(Long tenantId, String roleName) {
        String normalized = roleName.toUpperCase(Locale.ROOT);
        Role role = roleRepository.findByRoleName(normalized).orElse(null);
        tenantRolePermissionRepository.findByTenantIdAndRoleName(tenantId, normalized)
            .ifPresent(tenantRolePermissionRepository::delete);
        RolePermissionsDto dto = new RolePermissionsDto();
        dto.setRoleName(normalized);
        dto.setPermissions(List.of());
        dto.setCustomized(false);
        dto.setProtectedRole(PROTECTED_ROLES.contains(normalized));
        dto.setRoleFamily(role != null && role.getRoleFamily() != null
            ? role.getRoleFamily().name()
            : inferFamilyFromName(normalized).name());
        return dto;
    }

    @Transactional
    public void deleteRole(String roleName) {
        String normalized = roleName.toUpperCase(Locale.ROOT);
        if (PROTECTED_ROLES.contains(normalized)) {
            throw new IllegalArgumentException("Cannot delete protected role: " + normalized);
        }
        Role role = roleRepository.findByRoleName(normalized)
            .orElseThrow(() -> new IllegalArgumentException("Unknown role: " + roleName));

        long users = userRepository.countByRoleOrSupplierRole(role);
        if (users > 0) {
            throw new IllegalArgumentException(
                "Cannot delete role " + normalized + ": " + users + " user(s) still assigned. Reassign them first.");
        }

        tenantRolePermissionRepository.deleteByRoleName(normalized);
        roleRepository.delete(role);
        log.info("Deleted role {}", normalized);
    }

    /**
     * One-time materialize of catalog suggested permissions into tenant rows.
     * Runs only when the tenant has no RBAC rows yet — never overwrites admin edits.
     */
    @Transactional
    public int materializeCatalogDefaults(Long tenantId) {
        if (!tenantRolePermissionRepository.findByTenantId(tenantId).isEmpty()) {
            return 0;
        }
        int created = 0;
        for (var entry : PermissionCatalog.allDefaults().entrySet()) {
            String roleName = entry.getKey();
            if ("SUPER_ADMIN".equals(roleName)) continue;
            if (roleRepository.findByRoleName(roleName).isEmpty()) continue;
            saveTenantPermissions(tenantId, roleName, entry.getValue());
            created++;
        }
        if (created > 0) {
            log.info("Materialized {} catalog RBAC defaults for tenant {}", created, tenantId);
        }
        return created;
    }

    public static RoleFamily inferFamilyFromName(String roleName) {
        if (roleName == null || roleName.isBlank()) return RoleFamily.BUYER;
        String r = roleName.toUpperCase(Locale.ROOT);
        if ("SUPER_ADMIN".equals(r)) return RoleFamily.PLATFORM;
        if (r.equals("VENDOR") || r.startsWith("VENDOR_")) return RoleFamily.VENDOR;
        return RoleFamily.BUYER;
    }

    private RoleFamily resolveFamily(String raw, String roleName) {
        if (raw != null && !raw.isBlank()) {
            return parseFamily(raw);
        }
        return inferFamilyFromName(roleName);
    }

    private RoleFamily parseFamily(String raw) {
        try {
            return RoleFamily.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (Exception e) {
            throw new IllegalArgumentException("roleFamily must be BUYER or VENDOR");
        }
    }

    private RolePermissionsDto toDto(Role role, List<String> permissions, boolean customized) {
        RolePermissionsDto dto = new RolePermissionsDto();
        String name = role.getRoleName() != null ? role.getRoleName().toUpperCase(Locale.ROOT) : "";
        dto.setRoleName(name);
        dto.setPermissions(permissions);
        dto.setCustomized(customized);
        dto.setProtectedRole(PROTECTED_ROLES.contains(name));
        RoleFamily family = role.getRoleFamily() != null ? role.getRoleFamily() : inferFamilyFromName(name);
        dto.setRoleFamily(family.name());
        return dto;
    }

    private void saveTenantPermissions(Long tenantId, String roleName, List<String> permissions) {
        TenantRolePermission row = tenantRolePermissionRepository
            .findByTenantIdAndRoleName(tenantId, roleName)
            .orElseGet(() -> {
                TenantRolePermission t = new TenantRolePermission();
                t.setTenantId(tenantId);
                t.setRoleName(roleName);
                return t;
            });
        try {
            row.setPermissionsJson(objectMapper.writeValueAsString(permissions));
        } catch (Exception e) {
            throw new RuntimeException("Failed to serialize permissions", e);
        }
        tenantRolePermissionRepository.save(row);
    }

    private String normalizeRoleName(String raw) {
        return raw.trim().toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9_]+", "_")
            .replaceAll("_+", "_")
            .replaceAll("^_|_$", "");
    }

    private List<String> parsePermissions(String json) {
        if (json == null || json.isBlank()) return List.of();
        try {
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (Exception e) {
            log.warn("Could not parse permissions JSON: {}", e.getMessage());
            return List.of();
        }
    }
}
