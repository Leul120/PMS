package com.procurement.procurementservice.repository;

import com.procurement.procurementservice.entity.ContractLine;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ContractLineRepository extends JpaRepository<ContractLine, Long> {
    List<ContractLine> findByContractIdOrderByLineNumberAsc(Long contractId);

    Optional<ContractLine> findByContractIdAndItemCodeIgnoreCase(Long contractId, String itemCode);

    @Modifying(clearAutomatically = true)
    @Query("DELETE FROM ContractLine l WHERE l.contractId = :contractId")
    int deleteByContractId(@Param("contractId") Long contractId);
}
