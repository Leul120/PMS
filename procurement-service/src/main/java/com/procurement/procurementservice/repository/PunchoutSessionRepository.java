package com.procurement.procurementservice.repository;

import com.procurement.procurementservice.entity.PunchoutSession;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface PunchoutSessionRepository extends JpaRepository<PunchoutSession, Long> {
    Optional<PunchoutSession> findBySessionToken(String sessionToken);

    Optional<PunchoutSession> findByIdAndTenantId(Long id, Long tenantId);
}
