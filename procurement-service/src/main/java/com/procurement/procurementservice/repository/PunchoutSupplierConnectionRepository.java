package com.procurement.procurementservice.repository;

import com.procurement.procurementservice.entity.PunchoutSupplierConnection;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface PunchoutSupplierConnectionRepository extends JpaRepository<PunchoutSupplierConnection, Long> {
    Optional<PunchoutSupplierConnection> findByTenantId(Long tenantId);
}
