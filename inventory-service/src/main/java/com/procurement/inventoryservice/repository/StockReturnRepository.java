package com.procurement.inventoryservice.repository;

import com.procurement.inventoryservice.entity.StockReturn;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface StockReturnRepository extends JpaRepository<StockReturn, Long> {
    List<StockReturn> findByTenantIdOrderByCreatedAtDesc(Long tenantId);
    Optional<StockReturn> findByIdAndTenantId(Long id, Long tenantId);
}
