package com.procurement.authservice.repository;

import com.procurement.authservice.entity.AuditLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {
    List<AuditLog> findByUserIdOrderByTimestampDesc(Long userId);
    List<AuditLog> findTop100ByOrderByTimestampDesc();
    List<AuditLog> findTop100ByTenantIdOrderByTimestampDesc(Long tenantId);
    List<AuditLog> findByTenantIdAndUserIdOrderByTimestampDesc(Long tenantId, Long userId);

    @Query("""
        SELECT a FROM AuditLog a
        WHERE (:tenantId IS NULL OR a.tenantId = :tenantId)
          AND (:actionType IS NULL OR LOWER(a.actionType) LIKE LOWER(CONCAT('%', :actionType, '%')))
          AND (:entityAffected IS NULL OR LOWER(a.entityAffected) LIKE LOWER(CONCAT('%', :entityAffected, '%')))
          AND (
            :q IS NULL OR
            LOWER(COALESCE(a.actionType, '')) LIKE LOWER(CONCAT('%', :q, '%')) OR
            LOWER(COALESCE(a.entityAffected, '')) LIKE LOWER(CONCAT('%', :q, '%')) OR
            LOWER(COALESCE(a.oldValue, '')) LIKE LOWER(CONCAT('%', :q, '%')) OR
            LOWER(COALESCE(a.newValue, '')) LIKE LOWER(CONCAT('%', :q, '%'))
          )
        ORDER BY a.timestamp DESC
        """)
    List<AuditLog> search(
        @Param("tenantId") Long tenantId,
        @Param("actionType") String actionType,
        @Param("entityAffected") String entityAffected,
        @Param("q") String q);
}
