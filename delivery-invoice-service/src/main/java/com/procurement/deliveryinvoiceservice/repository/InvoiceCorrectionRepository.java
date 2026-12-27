package com.procurement.deliveryinvoiceservice.repository;

import com.procurement.deliveryinvoiceservice.entity.InvoiceCorrection;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface InvoiceCorrectionRepository extends JpaRepository<InvoiceCorrection, Long> {
    List<InvoiceCorrection> findByInvoiceIdOrderBySubmittedAtDesc(Long invoiceId);
}
