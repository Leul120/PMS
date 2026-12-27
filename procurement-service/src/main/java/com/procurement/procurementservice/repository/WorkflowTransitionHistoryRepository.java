package com.procurement.procurementservice.repository;
import com.procurement.procurementservice.entity.WorkflowTransitionHistory; import org.springframework.data.jpa.repository.JpaRepository; import java.util.List;
public interface WorkflowTransitionHistoryRepository extends JpaRepository<WorkflowTransitionHistory,Long>{ List<WorkflowTransitionHistory> findByTenantIdAndEntityTypeAndEntityIdOrderByOccurredAtDesc(Long tenantId,String entityType,Long entityId); }
