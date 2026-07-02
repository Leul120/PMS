package com.procurement.inventoryservice.repository;

import com.procurement.inventoryservice.entity.HandlingUnit;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface HandlingUnitRepository extends JpaRepository<HandlingUnit, Long> {
    List<HandlingUnit> findByTenantIdOrderByCreatedAtDesc(Long tenantId);

    Optional<HandlingUnit> findByTenantIdAndHuCode(Long tenantId, String huCode);

    Optional<HandlingUnit> findByIdAndTenantId(Long id, Long tenantId);

    List<HandlingUnit> findByTenantIdAndPackOrderId(Long tenantId, Long packOrderId);
}
