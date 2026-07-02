package com.procurement.inventoryservice.repository;

import com.procurement.inventoryservice.entity.PurchaseSupply;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface PurchaseSupplyRepository extends JpaRepository<PurchaseSupply, Long> {
    Optional<PurchaseSupply> findByTenantIdAndPoId(Long tenantId, Long poId);
    List<PurchaseSupply> findByTenantIdOrderByCreatedAtDesc(Long tenantId);
    List<PurchaseSupply> findByTenantIdAndStatusIn(Long tenantId, List<String> statuses);
}
