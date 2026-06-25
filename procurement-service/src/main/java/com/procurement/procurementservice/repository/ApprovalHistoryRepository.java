package com.procurement.procurementservice.repository;

import com.procurement.procurementservice.entity.ApprovalHistory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ApprovalHistoryRepository extends JpaRepository<ApprovalHistory, Long> {
    List<ApprovalHistory> findByRequisitionRequisitionId(Long requisitionId);

    List<ApprovalHistory> findByRequisitionRequisitionIdOrderByApprovedAtAsc(Long requisitionId);

    boolean existsByRequisitionRequisitionIdAndApproverIdAndApprovalLevel(
            Long requisitionId, Long approverId, Integer approvalLevel);

    List<ApprovalHistory> findByPurchaseOrderPoIdOrderByApprovedAtAsc(Long poId);

    boolean existsByPurchaseOrderPoIdAndApproverIdAndApprovalLevel(
            Long poId, Long approverId, Integer approvalLevel);
}
