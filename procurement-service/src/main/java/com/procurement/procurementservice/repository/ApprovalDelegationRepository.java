package com.procurement.procurementservice.repository;

import com.procurement.procurementservice.entity.ApprovalDelegation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface ApprovalDelegationRepository extends JpaRepository<ApprovalDelegation, Long> {

    List<ApprovalDelegation> findByTenantIdAndDelegateUserIdAndActiveTrue(Long tenantId, Long delegateUserId);

    List<ApprovalDelegation> findByTenantIdOrderByCreatedAtDesc(Long tenantId);

    @Query("""
        select d from ApprovalDelegation d
        where d.tenantId = :tenantId
          and d.delegateUserId = :delegateUserId
          and d.active = true
          and lower(d.delegatedRole) = lower(:role)
          and (d.entityType is null or d.entityType = :entityType)
          and (d.startsAt is null or d.startsAt <= :now)
          and (d.endsAt is null or d.endsAt >= :now)
        """)
    List<ApprovalDelegation> findActiveForDelegate(
        @Param("tenantId") Long tenantId,
        @Param("delegateUserId") Long delegateUserId,
        @Param("role") String role,
        @Param("entityType") String entityType,
        @Param("now") LocalDateTime now);
}
