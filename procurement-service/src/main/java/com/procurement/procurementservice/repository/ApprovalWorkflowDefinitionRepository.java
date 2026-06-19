package com.procurement.procurementservice.repository;

import com.procurement.procurementservice.entity.ApprovalWorkflowDefinition;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ApprovalWorkflowDefinitionRepository extends JpaRepository<ApprovalWorkflowDefinition, Long> {
    Optional<ApprovalWorkflowDefinition> findByTenantIdAndEntityTypeAndActiveTrue(Long tenantId, String entityType);
    List<ApprovalWorkflowDefinition> findByTenantIdOrderByEntityTypeAscNameAsc(Long tenantId);
    Optional<ApprovalWorkflowDefinition> findByIdAndTenantId(Long id, Long tenantId);
}
