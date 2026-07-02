package com.procurement.inventoryservice.repository;

import com.procurement.inventoryservice.entity.StockCostLayer;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface StockCostLayerRepository extends JpaRepository<StockCostLayer, Long> {
    List<StockCostLayer> findByTenantIdAndItemIdAndRemainingQuantityGreaterThanOrderByReceivedAtAsc(
        Long tenantId, Long itemId, Integer remainingQuantity);
    List<StockCostLayer> findByTenantIdAndItemId(Long tenantId, Long itemId);
}
