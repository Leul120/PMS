package com.procurement.inventoryservice.repository;

import com.procurement.inventoryservice.entity.AttributeDefinition;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface AttributeDefinitionRepository extends JpaRepository<AttributeDefinition, Long> {
    List<AttributeDefinition> findByTenantId(Long tenantId);
    List<AttributeDefinition> findByTenantIdAndEntityType(Long tenantId, String entityType);
    Optional<AttributeDefinition> findByTenantIdAndEntityTypeAndAttrKey(
        Long tenantId, String entityType, String attrKey);
}
