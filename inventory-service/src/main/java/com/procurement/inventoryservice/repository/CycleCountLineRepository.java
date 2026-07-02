package com.procurement.inventoryservice.repository;

import com.procurement.inventoryservice.entity.CycleCountLine;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface CycleCountLineRepository extends JpaRepository<CycleCountLine, Long> {
    List<CycleCountLine> findByTenantId(Long tenantId);
    List<CycleCountLine> findByCycleCountId(Long cycleCountId);
    List<CycleCountLine> findByTenantIdAndCycleCountId(Long tenantId, Long cycleCountId);
}
