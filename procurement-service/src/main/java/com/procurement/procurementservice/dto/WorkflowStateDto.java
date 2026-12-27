package com.procurement.procurementservice.dto;

import lombok.Data;

@Data
public class WorkflowStateDto {
    private String stateKey;
    private String label;
    private Integer displayOrder;
    private Boolean initialState;
    private Boolean terminalState;
}
