package com.procurement.deliveryinvoiceservice.repository;

import com.procurement.deliveryinvoiceservice.entity.DeliveryReturn;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface DeliveryReturnRepository extends JpaRepository<DeliveryReturn, Long> {
    List<DeliveryReturn> findByDeliveryIdOrderByRequestedAtDesc(Long deliveryId);
}
