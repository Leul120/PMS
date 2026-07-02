package com.procurement.inventoryservice.repository;

import com.procurement.inventoryservice.entity.PackOrder;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PackOrderRepository extends JpaRepository<PackOrder, Long> {
    List<PackOrder> findByTenantIdOrderByCreatedAtDesc(Long tenantId);
    Optional<PackOrder> findByIdAndTenantId(Long id, Long tenantId);
}
