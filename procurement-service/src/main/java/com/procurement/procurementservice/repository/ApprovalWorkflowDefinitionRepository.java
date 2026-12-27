package com.procurement.procurementservice.repository;

import com.procurement.procurementservice.entity.ApprovalWorkflowDefinition;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ApprovalWorkflowDefinitionRepository extends JpaRepository<ApprovalWorkflowDefinition, Long> {
    Optional<ApprovalWorkflowDefinition> findFirstByTenantIdAndEntityTypeAndActiveTrue(Long tenantId, String entityType);
    List<ApprovalWorkflowDefinition> findByTenantIdAndEntityTypeAndActiveTrue(Long tenantId, String entityType);
    Optional<ApprovalWorkflowDefinition> findByTenantIdAndEntityTypeAndName(Long tenantId, String entityType, String name);
    List<ApprovalWorkflowDefinition> findByTenantIdOrderByEntityTypeAscNameAsc(Long tenantId);
    Optional<ApprovalWorkflowDefinition> findByIdAndTenantId(Long id, Long tenantId);
}
