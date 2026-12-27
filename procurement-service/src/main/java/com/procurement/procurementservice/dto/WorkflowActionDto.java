package com.procurement.procurementservice.dto;
import lombok.Builder;
import lombok.Data;
@Data @Builder public class WorkflowActionDto { private String key; private String label; private String category; private String description; private boolean requiresDocument; }
