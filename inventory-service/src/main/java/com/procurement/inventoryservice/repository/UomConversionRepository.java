package com.procurement.inventoryservice.repository;

import com.procurement.inventoryservice.entity.UomConversion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface UomConversionRepository extends JpaRepository<UomConversion, Long> {
    List<UomConversion> findByTenantId(Long tenantId);
    List<UomConversion> findByTenantIdAndItemId(Long tenantId, Long itemId);
    Optional<UomConversion> findByTenantIdAndItemIdAndFromUomAndToUom(
        Long tenantId, Long itemId, String fromUom, String toUom);
}
