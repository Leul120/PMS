package com.procurement.procurementservice.repository;

import com.procurement.procurementservice.entity.ProcurementPolicyRule;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ProcurementPolicyRuleRepository extends JpaRepository<ProcurementPolicyRule, Long> {
    List<ProcurementPolicyRule> findByTenantIdAndActiveTrueOrderByPriorityAsc(Long tenantId);

    List<ProcurementPolicyRule> findByTenantIdOrderByPriorityAsc(Long tenantId);
}
