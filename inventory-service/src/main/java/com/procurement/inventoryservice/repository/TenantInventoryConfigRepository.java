package com.procurement.inventoryservice.repository;

import com.procurement.inventoryservice.entity.TenantInventoryConfig;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface TenantInventoryConfigRepository extends JpaRepository<TenantInventoryConfig, Long> {
    Optional<TenantInventoryConfig> findByTenantId(Long tenantId);
}
