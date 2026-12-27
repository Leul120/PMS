package com.procurement.deliveryinvoiceservice.repository;

import com.procurement.deliveryinvoiceservice.entity.DeliveryLine;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DeliveryLineRepository extends JpaRepository<DeliveryLine, Long> {
}
