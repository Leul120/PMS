package com.procurement.inventoryservice.repository;

import com.procurement.inventoryservice.entity.StockTransfer;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface StockTransferRepository extends JpaRepository<StockTransfer, Long> {
    List<StockTransfer> findByTenantId(Long tenantId);
    List<StockTransfer> findByTenantIdAndStatus(Long tenantId, String status);
    Optional<StockTransfer> findByTenantIdAndTransferNumber(Long tenantId, String transferNumber);
    List<StockTransfer> findByTenantIdAndFromLocationId(Long tenantId, Long fromLocationId);
    List<StockTransfer> findByTenantIdAndToLocationId(Long tenantId, Long toLocationId);
}
