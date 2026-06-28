package com.procurement.deliveryinvoiceservice.repository;

import com.procurement.deliveryinvoiceservice.entity.MatchToleranceSettings;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface MatchToleranceSettingsRepository extends JpaRepository<MatchToleranceSettings, Long> {
    Optional<MatchToleranceSettings> findByTenantId(Long tenantId);
}
