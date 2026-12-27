package com.procurement.deliveryinvoiceservice.repository;

import com.procurement.deliveryinvoiceservice.entity.InvoiceLine;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;

public interface InvoiceLineRepository extends JpaRepository<InvoiceLine, Long> {
    /** Already-approved quantity, excluding the invoice currently being matched. */
    @Query("""
        select coalesce(sum(line.quantity), 0)
        from InvoiceLine line
        where line.deliveryLineId = :deliveryLineId
          and line.invoice.invoiceId <> :invoiceId
          and line.invoice.status in ('Approved', 'Partially Paid', 'Paid')
        """)
    BigDecimal approvedBilledQuantityForDeliveryLine(
        @Param("deliveryLineId") Long deliveryLineId,
        @Param("invoiceId") Long invoiceId);
}
