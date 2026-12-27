package com.procurement.procurementservice.repository;

import com.procurement.procurementservice.entity.WorkflowState;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface WorkflowStateRepository extends JpaRepository<WorkflowState, Long> {
    List<WorkflowState> findByWorkflowIdOrderByDisplayOrderAsc(Long workflowId);
    void deleteByWorkflowId(Long workflowId);
}
