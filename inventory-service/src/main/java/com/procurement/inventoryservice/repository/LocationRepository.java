package com.procurement.inventoryservice.repository;

import com.procurement.inventoryservice.entity.Location;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface LocationRepository extends JpaRepository<Location, Long> {
    List<Location> findByTenantId(Long tenantId);
    Optional<Location> findByTenantIdAndCode(Long tenantId, String code);
    List<Location> findByParentLocationId(Long parentLocationId);
    List<Location> findByTenantIdAndActive(Long tenantId, boolean active);
    List<Location> findByTenantIdAndType(Long tenantId, String type);
}
