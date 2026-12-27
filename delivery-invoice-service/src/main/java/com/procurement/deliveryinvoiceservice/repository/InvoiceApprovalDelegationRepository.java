package com.procurement.deliveryinvoiceservice.repository;

import com.procurement.deliveryinvoiceservice.entity.InvoiceApprovalDelegation;
import org.springframework.data.jpa.repository.JpaRepository;
import java.time.LocalDate;
import java.util.List;

public interface InvoiceApprovalDelegationRepository extends JpaRepository<InvoiceApprovalDelegation, Long> {
    List<InvoiceApprovalDelegation> findAllByOrderByStartDateDesc();
    boolean existsByDelegatorIdAndDelegateIdAndActiveTrueAndStartDateLessThanEqualAndEndDateGreaterThanEqual(
        Long delegatorId, Long delegateId, LocalDate start, LocalDate end);
}
