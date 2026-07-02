package com.procurement.inventoryservice.repository;

import com.procurement.inventoryservice.entity.StockTransferLine;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface StockTransferLineRepository extends JpaRepository<StockTransferLine, Long> {
    List<StockTransferLine> findByTenantId(Long tenantId);
    List<StockTransferLine> findByTransferId(Long transferId);
    List<StockTransferLine> findByTenantIdAndTransferId(Long tenantId, Long transferId);
}
