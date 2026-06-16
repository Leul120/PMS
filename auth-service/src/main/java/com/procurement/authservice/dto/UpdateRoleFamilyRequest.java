package com.procurement.authservice.dto;

import lombok.Data;

@Data
public class UpdateRoleFamilyRequest {
    /** BUYER or VENDOR */
    private String roleFamily;
}
