package com.procurement.inventoryservice.repository;

import com.procurement.inventoryservice.entity.LotBatch;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface LotBatchRepository extends JpaRepository<LotBatch, Long> {
    List<LotBatch> findByTenantId(Long tenantId);
    List<LotBatch> findByTenantIdAndItemId(Long tenantId, Long itemId);
    List<LotBatch> findByTenantIdAndLocationId(Long tenantId, Long locationId);
    List<LotBatch> findByTenantIdAndStatus(Long tenantId, String status);
    List<LotBatch> findByTenantIdAndLotNumber(Long tenantId, String lotNumber);
    Optional<LotBatch> findByTenantIdAndItemIdAndLotNumberAndLocationId(
        Long tenantId, Long itemId, String lotNumber, Long locationId);
}
