package com.procurement.inventoryservice.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class AttributeDefinitionRequest {

    /** ITEM | LOCATION | MOVEMENT */
    @NotBlank(message = "entityType is required")
    private String entityType;

    @NotBlank(message = "attrKey is required")
    private String attrKey;

    private String label;

    /** STRING | NUMBER | BOOLEAN | DATE | SELECT */
    @NotBlank(message = "dataType is required")
    private String dataType;

    private boolean required;

    private java.util.List<String> options;

    private String visibleToRoles;

    private java.math.BigDecimal minValue;
    private java.math.BigDecimal maxValue;
    private Integer minLength;
    private Integer maxLength;
    private String pattern;

    private int sortOrder;
}
