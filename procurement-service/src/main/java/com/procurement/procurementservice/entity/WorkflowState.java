package com.procurement.procurementservice.entity;

import jakarta.persistence.*;
import lombok.Data;
import org.hibernate.annotations.Filter;

@Entity
@Table(name = "workflow_states", uniqueConstraints = {
    @UniqueConstraint(name = "uk_workflow_state_key", columnNames = {"workflowId", "stateKey"})
})
@Filter(name = "tenantFilter", condition = "tenant_id = :tenantId")
@Data
public class WorkflowState {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false) private Long tenantId;
    @Column(nullable = false) private Long workflowId;
    @Column(nullable = false, length = 80) private String stateKey;
    @Column(nullable = false, length = 120) private String label;
    private Integer displayOrder = 1;
    private boolean initialState;
    private boolean terminalState;
}
