package com.procurement.procurementservice.repository;

import com.procurement.procurementservice.entity.ApprovalWorkflowStep;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ApprovalWorkflowStepRepository extends JpaRepository<ApprovalWorkflowStep, Long> {
    List<ApprovalWorkflowStep> findByWorkflowIdOrderByStepOrderAsc(Long workflowId);
    void deleteByWorkflowId(Long workflowId);
}
