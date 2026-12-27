package com.procurement.procurementservice.repository;

import com.procurement.procurementservice.entity.ErpConnection;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ErpConnectionRepository extends JpaRepository<ErpConnection, Long> {
    Optional<ErpConnection> findByTenantId(Long tenantId);
}
