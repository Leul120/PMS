package com.procurement.inventoryservice.repository;

import com.procurement.inventoryservice.entity.PickWave;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PickWaveRepository extends JpaRepository<PickWave, Long> {
    List<PickWave> findByTenantIdOrderByCreatedAtDesc(Long tenantId);
    Optional<PickWave> findByIdAndTenantId(Long id, Long tenantId);
}
