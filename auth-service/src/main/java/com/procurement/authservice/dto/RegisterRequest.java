package com.procurement.authservice.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class RegisterRequest {
    @NotBlank
    private String fullName;

    @NotBlank
    @Email
    private String email;

    @NotBlank
    @Size(min = 8, max = 20)
    private String password;

    private String phoneNumber;

    /**
     * Optional for vendor self-registration (when companyName is set the backend
     * assigns the default vendor-owner role by roleFamily). Required for other flows.
     */
    private String roleName;

    /** Optional tenant domain; defaults to the default tenant if omitted. */
    private String tenantDomain;

    /** Company name — required for vendor self-registration */
    private String companyName;
}
