package com.procurement.inventoryservice.repository;

import com.procurement.inventoryservice.entity.CycleCount;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface CycleCountRepository extends JpaRepository<CycleCount, Long> {
    List<CycleCount> findByTenantId(Long tenantId);
    List<CycleCount> findByTenantIdAndLocationId(Long tenantId, Long locationId);
    List<CycleCount> findByTenantIdAndStatus(Long tenantId, String status);
}
