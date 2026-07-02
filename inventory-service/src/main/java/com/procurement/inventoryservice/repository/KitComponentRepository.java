package com.procurement.inventoryservice.repository;

import com.procurement.inventoryservice.entity.KitComponent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface KitComponentRepository extends JpaRepository<KitComponent, Long> {
    List<KitComponent> findByTenantIdAndKitItemId(Long tenantId, Long kitItemId);
    List<KitComponent> findByTenantId(Long tenantId);
    void deleteByTenantIdAndKitItemId(Long tenantId, Long kitItemId);
}
