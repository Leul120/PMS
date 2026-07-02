package com.procurement.inventoryservice.repository;

import com.procurement.inventoryservice.entity.PendingAdjustment;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PendingAdjustmentRepository extends JpaRepository<PendingAdjustment, Long> {

    Page<PendingAdjustment> findByTenantIdAndStatus(Long tenantId, String status, Pageable pageable);

    Page<PendingAdjustment> findByTenantId(Long tenantId, Pageable pageable);

    Optional<PendingAdjustment> findByIdAndTenantId(Long id, Long tenantId);

    long countByTenantIdAndStatus(Long tenantId, String status);
}
