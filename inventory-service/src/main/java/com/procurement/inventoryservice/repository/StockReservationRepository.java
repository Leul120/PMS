package com.procurement.inventoryservice.repository;

import com.procurement.inventoryservice.entity.StockReservation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface StockReservationRepository extends JpaRepository<StockReservation, Long> {
    List<StockReservation> findByTenantId(Long tenantId);
    List<StockReservation> findByTenantIdAndItemId(Long tenantId, Long itemId);
    List<StockReservation> findByTenantIdAndStatus(Long tenantId, String status);
    List<StockReservation> findByReferenceTypeAndReferenceIdAndStatus(
        String referenceType, Long referenceId, String status);
}
