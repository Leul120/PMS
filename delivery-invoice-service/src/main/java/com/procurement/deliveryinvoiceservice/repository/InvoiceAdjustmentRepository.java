package com.procurement.deliveryinvoiceservice.repository;
import com.procurement.deliveryinvoiceservice.entity.InvoiceAdjustment;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
public interface InvoiceAdjustmentRepository extends JpaRepository<InvoiceAdjustment,Long> {
    List<InvoiceAdjustment> findByInvoiceIdOrderByCreatedAtDesc(Long invoiceId);
    long countByInvoiceIdAndStatus(Long invoiceId, String status);
    boolean existsByInvoiceIdAndStatus(Long invoiceId, String status);
}
