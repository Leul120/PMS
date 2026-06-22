package com.procurement.procurementservice.repository;

import com.procurement.procurementservice.entity.TenantBudget;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;

@Repository
public interface TenantBudgetRepository extends JpaRepository<TenantBudget, Long> {
    List<TenantBudget> findByTenantIdAndActiveTrueOrderByPeriodStartDesc(Long tenantId);

    List<TenantBudget> findByTenantIdOrderByPeriodStartDesc(Long tenantId);

    List<TenantBudget> findByTenantIdAndActiveTrueAndPeriodStartLessThanEqualAndPeriodEndGreaterThanEqual(
        Long tenantId, LocalDate onOrAfter, LocalDate onOrBefore);
}
