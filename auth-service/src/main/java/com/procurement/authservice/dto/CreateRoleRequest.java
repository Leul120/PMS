package com.procurement.authservice.dto;

import lombok.Data;

import java.util.List;

@Data
public class CreateRoleRequest {
    private String roleName;
    private List<String> permissions;
    private String description;
    /** BUYER or VENDOR — defaults from name (VENDOR_*) when omitted. */
    private String roleFamily;
}
