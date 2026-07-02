package com.procurement.inventoryservice.repository;

import com.procurement.inventoryservice.entity.ReplenishmentSuggestion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ReplenishmentSuggestionRepository extends JpaRepository<ReplenishmentSuggestion, Long> {
    List<ReplenishmentSuggestion> findByTenantIdAndStatusOrderByCreatedAtDesc(Long tenantId, String status);
    List<ReplenishmentSuggestion> findByTenantIdOrderByCreatedAtDesc(Long tenantId);
    Optional<ReplenishmentSuggestion> findByTenantIdAndItemIdAndStatus(Long tenantId, Long itemId, String status);

    List<ReplenishmentSuggestion> findByTenantIdAndRequisitionId(Long tenantId, Long requisitionId);
}
