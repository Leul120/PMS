package com.procurement.inventoryservice.repository;

import com.procurement.inventoryservice.entity.WarehouseTask;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface WarehouseTaskRepository extends JpaRepository<WarehouseTask, Long> {
    List<WarehouseTask> findByTenantIdOrderByPriorityDescCreatedAtAsc(Long tenantId);

    List<WarehouseTask> findByTenantIdAndStatusOrderByPriorityDescCreatedAtAsc(Long tenantId, String status);

    List<WarehouseTask> findByTenantIdAndAssignedToOrderByPriorityDescCreatedAtAsc(Long tenantId, Long assignedTo);

    Optional<WarehouseTask> findByIdAndTenantId(Long id, Long tenantId);

    List<WarehouseTask> findByTenantIdAndReferenceTypeAndReferenceId(Long tenantId, String referenceType, Long referenceId);
}
