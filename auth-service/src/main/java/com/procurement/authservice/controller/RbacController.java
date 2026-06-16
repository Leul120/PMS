package com.procurement.authservice.controller;

import com.procurement.authservice.dto.CreateRoleRequest;
import com.procurement.authservice.dto.RbacCatalogResponse;
import com.procurement.authservice.dto.RolePermissionsDto;
import com.procurement.authservice.dto.TenantRbacResponse;
import com.procurement.authservice.dto.UpdateRoleFamilyRequest;
import com.procurement.authservice.dto.UpdateRolePermissionsRequest;
import com.procurement.authservice.service.RbacService;
import com.procurement.authservice.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/auth/rbac")
@RequiredArgsConstructor
public class RbacController {

    private final RbacService rbacService;

    @GetMapping("/catalog")
    public ResponseEntity<RbacCatalogResponse> catalog() {
        return ResponseEntity.ok(rbacService.getCatalog());
    }

    @GetMapping("/me/permissions")
    public ResponseEntity<Map<String, List<String>>> myPermissions(
            @RequestParam(required = false) String role) {
        Long tenantId = TenantContext.requireCurrentTenant();
        String effectiveRole = role != null ? role : org.springframework.security.core.context
            .SecurityContextHolder.getContext().getAuthentication().getAuthorities().stream()
            .map(a -> a.getAuthority().replace("ROLE_", ""))
            .findFirst().orElse("");
        return ResponseEntity.ok(Map.of(
            "permissions", rbacService.effectivePermissions(tenantId, effectiveRole)
        ));
    }

    @GetMapping("/tenant/roles")
    @PreAuthorize("hasAnyAuthority('workflows:manage','settings:update','users:create','users:read','ROLE_SUPER_ADMIN')")
    public ResponseEntity<TenantRbacResponse> tenantRoles() {
        return ResponseEntity.ok(rbacService.listTenantRoles(TenantContext.requireCurrentTenant()));
    }

    @PostMapping("/tenant/roles")
    @PreAuthorize("hasAnyAuthority('workflows:manage','ROLE_SUPER_ADMIN')")
    public ResponseEntity<RolePermissionsDto> createRole(@RequestBody CreateRoleRequest request) {
        return ResponseEntity.ok(rbacService.createRole(
            TenantContext.requireCurrentTenant(), request));
    }

    @PutMapping("/tenant/roles/{roleName}")
    @PreAuthorize("hasAnyAuthority('workflows:manage','ROLE_SUPER_ADMIN')")
    public ResponseEntity<RolePermissionsDto> updateRole(
            @PathVariable String roleName,
            @RequestBody UpdateRolePermissionsRequest request) {
        return ResponseEntity.ok(rbacService.updateRolePermissions(
            TenantContext.requireCurrentTenant(), roleName, request.getPermissions()));
    }

    @PutMapping("/tenant/roles/{roleName}/family")
    @PreAuthorize("hasAnyAuthority('workflows:manage','ROLE_SUPER_ADMIN')")
    public ResponseEntity<RolePermissionsDto> updateRoleFamily(
            @PathVariable String roleName,
            @RequestBody UpdateRoleFamilyRequest request) {
        return ResponseEntity.ok(rbacService.updateRoleFamilyForTenant(
            TenantContext.requireCurrentTenant(), roleName, request.getRoleFamily()));
    }

    @PostMapping("/tenant/roles/{roleName}/reset")
    @PreAuthorize("hasAnyAuthority('workflows:manage','ROLE_SUPER_ADMIN')")
    public ResponseEntity<RolePermissionsDto> resetRole(@PathVariable String roleName) {
        return ResponseEntity.ok(rbacService.clearRolePermissions(
            TenantContext.requireCurrentTenant(), roleName));
    }

    /** @deprecated Prefer POST .../reset — kept for older clients. */
    @DeleteMapping("/tenant/roles/{roleName}")
    @PreAuthorize("hasAnyAuthority('workflows:manage','ROLE_SUPER_ADMIN')")
    public ResponseEntity<RolePermissionsDto> resetRoleLegacy(@PathVariable String roleName) {
        return ResponseEntity.ok(rbacService.clearRolePermissions(
            TenantContext.requireCurrentTenant(), roleName));
    }

    @DeleteMapping("/roles/{roleName}")
    @PreAuthorize("hasAnyAuthority('workflows:manage','ROLE_SUPER_ADMIN')")
    public ResponseEntity<Map<String, String>> deleteRole(@PathVariable String roleName) {
        rbacService.deleteRole(roleName);
        return ResponseEntity.ok(Map.of("status", "deleted", "roleName", roleName));
    }
}
