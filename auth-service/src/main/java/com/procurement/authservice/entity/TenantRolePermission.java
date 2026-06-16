package com.procurement.authservice.entity;

import jakarta.persistence.*;
import lombok.Data;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

@Entity
@Table(name = "tenant_role_permissions", uniqueConstraints = {
    @UniqueConstraint(name = "uk_tenant_role_perm", columnNames = {"tenantId", "roleName"})
})
@Data
public class TenantRolePermission {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long tenantId;

    @Column(nullable = false, length = 64)
    private String roleName;

    /** JSON array of permission keys, e.g. ["po:approve","inventory:read"] */
    @Column(nullable = false, columnDefinition = "TEXT")
    private String permissionsJson;

    @UpdateTimestamp
    private LocalDateTime updatedAt;
}
