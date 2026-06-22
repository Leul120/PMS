package com.procurement.procurementservice.repository;

import com.procurement.procurementservice.entity.PurchaseOrderChangeOrder;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface PurchaseOrderChangeOrderRepository extends JpaRepository<PurchaseOrderChangeOrder, Long> {
    List<PurchaseOrderChangeOrder> findByPurchaseOrderIdOrderByChangeNumberDesc(Long purchaseOrderId);

    List<PurchaseOrderChangeOrder> findByTenantIdAndStatusOrderByCreatedAtDesc(Long tenantId, String status);

    Optional<PurchaseOrderChangeOrder> findFirstByPurchaseOrderIdAndStatusInOrderByChangeNumberDesc(
        Long purchaseOrderId, List<String> statuses);

    int countByPurchaseOrderId(Long purchaseOrderId);
}
