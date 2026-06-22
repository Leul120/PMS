package com.procurement.procurementservice.repository;

import com.procurement.procurementservice.entity.Contract;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ContractRepository extends JpaRepository<Contract, Long> {
    List<Contract> findByTenantIdOrderByCreatedAtDesc(Long tenantId);

    List<Contract> findByTenantIdAndStatusOrderByCreatedAtDesc(Long tenantId, String status);

    Optional<Contract> findByTenantIdAndContractNumber(Long tenantId, String contractNumber);

    boolean existsByTenantIdAndContractNumber(Long tenantId, String contractNumber);
}
