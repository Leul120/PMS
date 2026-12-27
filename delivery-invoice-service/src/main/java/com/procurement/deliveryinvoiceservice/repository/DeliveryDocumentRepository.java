package com.procurement.deliveryinvoiceservice.repository;

import com.procurement.deliveryinvoiceservice.entity.DeliveryDocument;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface DeliveryDocumentRepository extends JpaRepository<DeliveryDocument, Long> {
    List<DeliveryDocument> findByDeliveryIdOrderByUploadedAtDesc(Long deliveryId);
    Optional<DeliveryDocument> findByDeliveryIdAndChecksumSha256(Long deliveryId, String checksumSha256);
}
