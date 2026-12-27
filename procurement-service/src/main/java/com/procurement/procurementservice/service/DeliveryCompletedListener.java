package com.procurement.procurementservice.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.procurement.procurementservice.entity.PurchaseOrder;
import com.procurement.procurementservice.entity.PurchaseOrderLine;
import com.procurement.procurementservice.repository.PurchaseOrderRepository;
import com.procurement.procurementservice.tenant.TenantContext;
import com.procurement.procurementservice.workflow.PurchaseOrderStatus;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.DltHandler;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.annotation.RetryableTopic;
import org.springframework.kafka.retrytopic.TopicSuffixingStrategy;
import org.springframework.retry.annotation.Backoff;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

/**
 * Applies delivery.completed to PO line receivedQuantity and status
 * (Partially Received / Delivered).
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class DeliveryCompletedListener {

    private final PurchaseOrderRepository poRepository;
    private final EventInboxService eventInboxService;
    private final OutboxService outboxService;

    @RetryableTopic(attempts = "3", backoff = @Backoff(delay = 2000, multiplier = 2.0),
        topicSuffixingStrategy = TopicSuffixingStrategy.SUFFIX_WITH_INDEX_VALUE)
    @KafkaListener(topics = "delivery.completed", groupId = "procurement-service-group")
    @Transactional
    public void onDeliveryCompleted(Map<String, Object> event) {
        if (event == null) return;
        Long tenantId = toLong(event.get("tenantId"));
        Long deliveryId = toLong(event.get("deliveryId"));
        Long poId = toLong(event.get("poId"));
        if (tenantId == null || deliveryId == null || poId == null) {
            log.warn("delivery.completed missing ids — ignoring");
            return;
        }
        TenantContext.setCurrentTenant(tenantId);
        try {
            String eventKey = EventInboxService.key("delivery.completed", deliveryId);
            if (!eventInboxService.tryBegin(tenantId, "delivery.completed", eventKey, "DELIVERY", deliveryId)) {
                return;
            }
            PurchaseOrder po = poRepository.findById(poId).orElse(null);
            if (po == null) {
                log.warn("PO {} not found for delivery {}", poId, deliveryId);
                return;
            }

            @SuppressWarnings("unchecked")
            List<Map<String, Object>> lines = event.get("lines") instanceof List<?> list
                ? (List<Map<String, Object>>) list : List.of();

            if (!lines.isEmpty() && po.getLines() != null) {
                for (Map<String, Object> lineEvt : lines) {
                    Long poLineId = toLong(lineEvt.get("poLineId"));
                    String itemCode = lineEvt.get("itemCode") != null
                        ? lineEvt.get("itemCode").toString().trim() : null;
                    int qty = toInt(lineEvt.get("quantityAccepted"));
                    if (qty <= 0) qty = toInt(lineEvt.get("quantityDelivered"));
                    if (qty <= 0) continue;
                    for (PurchaseOrderLine poLine : po.getLines()) {
                        boolean isAuthoritativeLine = poLineId != null && poLineId.equals(poLine.getLineId());
                        boolean isLegacyItemMatch = poLineId == null && itemCode != null && !itemCode.isBlank()
                            && poLine.getItemCode() != null && itemCode.equalsIgnoreCase(poLine.getItemCode().trim());
                        if (isAuthoritativeLine || isLegacyItemMatch) {
                            int current = poLine.getReceivedQuantity() != null
                                ? poLine.getReceivedQuantity() : 0;
                            poLine.setReceivedQuantity(current + qty);
                            break;
                        }
                    }
                }
            } else {
                // Header-only delivery: apply total delivered against first line / rollup
                int headerQty = toInt(event.get("quantityDelivered"));
                if (headerQty > 0 && po.getLines() != null && !po.getLines().isEmpty()) {
                    PurchaseOrderLine first = po.getLines().get(0);
                    int current = first.getReceivedQuantity() != null ? first.getReceivedQuantity() : 0;
                    first.setReceivedQuantity(current + headerQty);
                }
            }

            String newStatus = resolveReceiptStatus(po);
            String previous = po.getStatus();
            if (newStatus != null && !newStatus.equals(previous)) {
                try {
                    PurchaseOrderStatus.validateTransition(previous, newStatus);
                    po.setStatus(newStatus);
                } catch (RuntimeException ex) {
                    log.warn("Skipping PO {} status {} → {}: {}", poId, previous, newStatus, ex.getMessage());
                }
            }
            poRepository.save(po);

            Map<String, Object> out = new java.util.HashMap<>(event);
            out.put("poStatus", po.getStatus());
            outboxService.enqueue("po.receipt-updated", String.valueOf(poId), out);
            log.info("PO {} receipt updated from delivery {} → status {}", poId, deliveryId, po.getStatus());
        } finally {
            TenantContext.clear();
        }
    }

    @DltHandler
    public void onDlt(Map<String, Object> event) {
        log.error("delivery.completed DLT: {}", event);
    }

    private static String resolveReceiptStatus(PurchaseOrder po) {
        if (po.getLines() == null || po.getLines().isEmpty()) {
            return PurchaseOrderStatus.DELIVERED;
        }
        int ordered = 0;
        int received = 0;
        for (PurchaseOrderLine line : po.getLines()) {
            ordered += line.getQuantity() != null ? line.getQuantity() : 0;
            received += line.getReceivedQuantity() != null ? line.getReceivedQuantity() : 0;
        }
        if (received <= 0) return null;
        if (ordered > 0 && received >= ordered) return PurchaseOrderStatus.DELIVERED;
        return PurchaseOrderStatus.PARTIALLY_RECEIVED;
    }

    private static Long toLong(Object o) {
        if (o == null) return null;
        if (o instanceof Number n) return n.longValue();
        try { return Long.parseLong(o.toString()); } catch (Exception e) { return null; }
    }

    private static int toInt(Object o) {
        if (o == null) return 0;
        if (o instanceof Number n) return n.intValue();
        try { return Integer.parseInt(o.toString()); } catch (Exception e) { return 0; }
    }
}
