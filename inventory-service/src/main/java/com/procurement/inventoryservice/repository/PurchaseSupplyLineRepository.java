package com.procurement.inventoryservice.repository;

import com.procurement.inventoryservice.entity.PurchaseSupplyLine;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface PurchaseSupplyLineRepository extends JpaRepository<PurchaseSupplyLine, Long> {
    List<PurchaseSupplyLine> findByTenantIdAndItemCodeAndStatusIn(
        Long tenantId, String itemCode, List<String> statuses);

    @Query("""
        SELECT COALESCE(SUM(l.qtyOrdered - l.qtyReceived - l.qtyCancelled), 0)
        FROM PurchaseSupplyLine l
        WHERE l.tenantId = :tenantId AND l.itemCode = :itemCode
          AND l.status IN ('OPEN', 'PARTIAL')
        """)
    Integer sumRemainingByItemCode(Long tenantId, String itemCode);

    List<PurchaseSupplyLine> findByTenantIdAndStatusIn(Long tenantId, List<String> statuses);
}
