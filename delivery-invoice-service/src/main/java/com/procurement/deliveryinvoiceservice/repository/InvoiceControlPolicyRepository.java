package com.procurement.deliveryinvoiceservice.repository;

import com.procurement.deliveryinvoiceservice.entity.InvoiceControlPolicy;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface InvoiceControlPolicyRepository extends JpaRepository<InvoiceControlPolicy, Long> {
    Optional<InvoiceControlPolicy> findByTenantId(Long tenantId);
}
