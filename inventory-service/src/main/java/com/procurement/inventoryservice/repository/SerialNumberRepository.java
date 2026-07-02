package com.procurement.inventoryservice.repository;

import com.procurement.inventoryservice.entity.SerialNumber;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface SerialNumberRepository extends JpaRepository<SerialNumber, Long> {
    List<SerialNumber> findByTenantId(Long tenantId);
    Optional<SerialNumber> findByTenantIdAndSerial(Long tenantId, String serial);
    List<SerialNumber> findByTenantIdAndItemId(Long tenantId, Long itemId);
    List<SerialNumber> findByTenantIdAndStatus(Long tenantId, String status);
    List<SerialNumber> findByReferenceTypeAndReferenceId(String referenceType, Long referenceId);
}
