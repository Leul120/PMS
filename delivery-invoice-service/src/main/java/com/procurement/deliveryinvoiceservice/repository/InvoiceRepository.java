package com.procurement.deliveryinvoiceservice.repository;

import com.procurement.deliveryinvoiceservice.entity.Invoice;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.List;
import java.time.LocalDate;

public interface InvoiceRepository extends JpaRepository<Invoice, Long>, JpaSpecificationExecutor<Invoice> {
    List<Invoice> findByPoId(Long poId);
    List<Invoice> findByVendorId(Long vendorId);
    boolean existsByTenantIdAndVendorIdAndVendorInvoiceNumber(Long tenantId, Long vendorId, String vendorInvoiceNumber);
    List<Invoice> findByStatusOrderByApprovalDueAtAsc(String status);
    List<Invoice> findByStatusAndApprovalDueAtBeforeOrderByApprovalDueAtAsc(String status, LocalDate dueDate);
    Page<Invoice> findAll(Pageable pageable);
}
