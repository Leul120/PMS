package com.procurement.procurementservice.repository;

import com.procurement.procurementservice.entity.RequisitionItemAllocation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface RequisitionItemAllocationRepository extends JpaRepository<RequisitionItemAllocation, Long> {
    List<RequisitionItemAllocation> findByRequisitionIdOrderByAllocatedAtDesc(Long requisitionId);
}
