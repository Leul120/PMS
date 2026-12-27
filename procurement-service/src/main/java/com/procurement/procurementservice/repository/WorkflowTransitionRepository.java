package com.procurement.procurementservice.repository;

import com.procurement.procurementservice.entity.WorkflowTransition;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface WorkflowTransitionRepository extends JpaRepository<WorkflowTransition, Long> {
    List<WorkflowTransition> findByWorkflowIdOrderByIdAsc(Long workflowId);
    Optional<WorkflowTransition> findByWorkflowIdAndFromStateAndToState(Long workflowId, String fromState, String toState);
    Optional<WorkflowTransition> findByIdAndTenantId(Long id, Long tenantId);
    void deleteByWorkflowId(Long workflowId);
}
