package com.procurement.deliveryinvoiceservice.repository;

import com.procurement.deliveryinvoiceservice.entity.Dispute;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface DisputeRepository extends JpaRepository<Dispute, Long> {
    List<Dispute> findByStatus(String status);
    List<Dispute> findByPoId(Long poId);
    List<Dispute> findByRaisedBy(Long raisedBy);
    List<Dispute> findByInvoiceIdOrderByRaisedAtDesc(Long invoiceId);
    Page<Dispute> findAll(Pageable pageable);
}
