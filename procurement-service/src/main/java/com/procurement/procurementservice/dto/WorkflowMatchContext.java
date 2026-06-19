package com.procurement.procurementservice.dto;

import lombok.Builder;
import lombok.Data;

/** Context used to filter workflow steps beyond amount. */
@Data
@Builder
public class WorkflowMatchContext {
    private String department;
    private String category;
    private String costCenter;

    public static WorkflowMatchContext of(String department, String category, String costCenter) {
        return WorkflowMatchContext.builder()
            .department(blankToNull(department))
            .category(blankToNull(category))
            .costCenter(blankToNull(costCenter))
            .build();
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
