package com.procurement.procurementservice.repository;

import com.procurement.procurementservice.entity.IdempotencyRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface IdempotencyRecordRepository extends JpaRepository<IdempotencyRecord, Long> {
    Optional<IdempotencyRecord> findByTenantIdAndIdempotencyKeyAndRouteHash(
        Long tenantId, String idempotencyKey, String routeHash);
}
