package com.procurement.inventoryservice.repository;

import com.procurement.inventoryservice.entity.ReasonCode;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ReasonCodeRepository extends JpaRepository<ReasonCode, Long> {
    List<ReasonCode> findByTenantId(Long tenantId);
    Optional<ReasonCode> findByTenantIdAndCode(Long tenantId, String code);
    List<ReasonCode> findByTenantIdAndActive(Long tenantId, boolean active);
}
