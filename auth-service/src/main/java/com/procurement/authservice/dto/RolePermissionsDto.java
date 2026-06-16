package com.procurement.authservice.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class RolePermissionsDto {
    private String roleName;
    private List<String> permissions;
    private boolean customized;
    /** True for platform roles that cannot be deleted (SUPER_ADMIN). */
    private boolean protectedRole;
    /** BUYER, VENDOR, or PLATFORM. */
    private String roleFamily;
}
