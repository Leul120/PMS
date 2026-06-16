package com.procurement.authservice.entity;

import com.procurement.authservice.domain.RoleFamily;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "\"Role\"")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Role {
    @Id
    private Long roleId;

    private String roleName;

    /** Legacy free-text field (not used for JWT permission keys). */
    private String permissions;

    /**
     * BUYER = procurement context, VENDOR = sales context, PLATFORM = super-admin.
     * Null falls back to name convention (VENDOR_*).
     */
    @Enumerated(EnumType.STRING)
    @Column(length = 32)
    private RoleFamily roleFamily;
}
