package com.procurement.authservice.repository;

import com.procurement.authservice.entity.TenantRolePermission;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface TenantRolePermissionRepository extends JpaRepository<TenantRolePermission, Long> {
    Optional<TenantRolePermission> findByTenantIdAndRoleName(Long tenantId, String roleName);
    List<TenantRolePermission> findByTenantId(Long tenantId);
    void deleteByTenantIdAndRoleName(Long tenantId, String roleName);

    void deleteByRoleName(String roleName);
}
