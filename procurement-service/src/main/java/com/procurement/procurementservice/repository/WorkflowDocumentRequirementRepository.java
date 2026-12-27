package com.procurement.procurementservice.repository;

import com.procurement.procurementservice.entity.WorkflowDocumentRequirement;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface WorkflowDocumentRequirementRepository extends JpaRepository<WorkflowDocumentRequirement, Long> {
    List<WorkflowDocumentRequirement> findByTransitionId(Long transitionId);
    void deleteByTransitionIdIn(List<Long> transitionIds);
}
