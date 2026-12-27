package com.procurement.deliveryinvoiceservice.repository;

import com.procurement.deliveryinvoiceservice.entity.InvoiceApprovalRule;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface InvoiceApprovalRuleRepository extends JpaRepository<InvoiceApprovalRule, Long> {
    List<InvoiceApprovalRule> findByActiveTrueOrderByPriorityAsc();
    List<InvoiceApprovalRule> findAllByOrderByPriorityAsc();
}
