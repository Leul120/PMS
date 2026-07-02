package com.procurement.inventoryservice.repository;

import com.procurement.inventoryservice.entity.StockPosition;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface StockPositionRepository extends JpaRepository<StockPosition, Long> {
    Optional<StockPosition> findByTenantIdAndItemIdAndLocationId(Long tenantId, Long itemId, Long locationId);
    List<StockPosition> findByTenantIdAndItemId(Long tenantId, Long itemId);
    List<StockPosition> findByTenantIdAndLocationId(Long tenantId, Long locationId);
    List<StockPosition> findByTenantIdAndItemCode(Long tenantId, String itemCode);

    @Query("SELECT COALESCE(SUM(p.onHand), 0) FROM StockPosition p WHERE p.tenantId = :tenantId AND p.itemId = :itemId")
    Integer sumOnHand(Long tenantId, Long itemId);

    @Query("SELECT COALESCE(SUM(p.reserved), 0) FROM StockPosition p WHERE p.tenantId = :tenantId AND p.itemId = :itemId")
    Integer sumReserved(Long tenantId, Long itemId);

    @Modifying
    @Query(value = "UPDATE stock_positions SET version = 0 WHERE version IS NULL", nativeQuery = true)
    int backfillNullVersions();
}
