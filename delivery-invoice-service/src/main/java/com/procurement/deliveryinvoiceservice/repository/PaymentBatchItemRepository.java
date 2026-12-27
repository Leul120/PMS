package com.procurement.deliveryinvoiceservice.repository;

import com.procurement.deliveryinvoiceservice.entity.PaymentBatchItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;

public interface PaymentBatchItemRepository extends JpaRepository<PaymentBatchItem, Long> {
    boolean existsByInvoiceIdAndBatch_StatusIn(Long invoiceId, Collection<String> statuses);
}
