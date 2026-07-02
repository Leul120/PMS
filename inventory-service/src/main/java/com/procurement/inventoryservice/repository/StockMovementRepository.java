package com.procurement.inventoryservice.repository;

import com.procurement.inventoryservice.entity.StockMovement;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface StockMovementRepository extends JpaRepository<StockMovement, Long> {
    List<StockMovement> findByTenantId(Long tenantId);
    Page<StockMovement> findByTenantId(Long tenantId, Pageable pageable);
    List<StockMovement> findByTenantIdAndItemId(Long tenantId, Long itemId);
    List<StockMovement> findByTenantIdAndLocationId(Long tenantId, Long locationId);
    List<StockMovement> findByReferenceTypeAndReferenceId(String referenceType, Long referenceId);
    List<StockMovement> findByTenantIdAndItemCode(Long tenantId, String itemCode);
    List<StockMovement> findByTenantIdAndLotNumber(Long tenantId, String lotNumber);
    List<StockMovement> findByTenantIdAndSerialNumberContaining(Long tenantId, String serialFragment);
}
