package com.procurement.procurementservice.repository;

import com.procurement.procurementservice.entity.ErpExportJob;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ErpExportJobRepository extends JpaRepository<ErpExportJob, Long> {
    List<ErpExportJob> findByTenantIdOrderByCreatedAtDesc(Long tenantId);

    List<ErpExportJob> findByTenantIdAndPoIdOrderByCreatedAtDesc(Long tenantId, Long poId);

    Optional<ErpExportJob> findByIdempotencyKey(String idempotencyKey);

    Optional<ErpExportJob> findFirstByTenantIdAndPoIdOrderByCreatedAtDesc(Long tenantId, Long poId);
}
