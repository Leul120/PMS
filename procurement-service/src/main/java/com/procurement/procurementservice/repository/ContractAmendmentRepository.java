package com.procurement.procurementservice.repository;

import com.procurement.procurementservice.entity.ContractAmendment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ContractAmendmentRepository extends JpaRepository<ContractAmendment, Long> {
    List<ContractAmendment> findByContractIdOrderByAmendmentVersionDesc(Long contractId);
}
