package com.procurement.procurementservice.repository;

import com.procurement.procurementservice.entity.ProcessedEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ProcessedEventRepository extends JpaRepository<ProcessedEvent, Long> {
    boolean existsByTenantIdAndEventKey(Long tenantId, String eventKey);
}
