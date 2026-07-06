package com.procurement.inventoryservice.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.procurement.inventoryservice.entity.OutboxEvent;
import com.procurement.inventoryservice.repository.OutboxEventRepository;
import com.procurement.inventoryservice.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class OutboxService {

    private final OutboxEventRepository outboxEventRepository;
    private final KafkaTemplate<String, Object> kafkaTemplate;
    private final ObjectMapper objectMapper;

    @Transactional
    public void enqueue(String topic, String messageKey, Object payload) {
        Long tenantId = TenantContext.getCurrentTenant();
        if (tenantId == null && payload != null) {
            // best-effort extract — callers should set TenantContext
            tenantId = 0L;
        }
        OutboxEvent event = new OutboxEvent();
        event.setTenantId(tenantId != null ? tenantId : 0L);
        event.setTopic(topic);
        event.setMessageKey(messageKey);
        try {
            event.setPayloadJson(objectMapper.writeValueAsString(payload));
        } catch (JsonProcessingException e) {
            throw new RuntimeException("Failed to serialize outbox payload", e);
        }
        event.setStatus("PENDING");
        outboxEventRepository.save(event);
    }

    @Scheduled(fixedDelayString = "${inventory.outbox.poll-ms:2000}")
    @Transactional
    public void publishPending() {
        List<OutboxEvent> batch = outboxEventRepository.findTop50ByStatusOrderByCreatedAtAsc("PENDING");
        for (OutboxEvent event : batch) {
            try {
                Object payload = objectMapper.readValue(event.getPayloadJson(), Object.class);
                if (event.getMessageKey() != null) {
                    kafkaTemplate.send(event.getTopic(), event.getMessageKey(), payload).get();
                } else {
                    kafkaTemplate.send(event.getTopic(), payload).get();
                }
                event.setStatus("SENT");
                event.setSentAt(LocalDateTime.now());
                event.setLastError(null);
            } catch (Exception e) {
                event.setAttempts(event.getAttempts() + 1);
                event.setLastError(e.getMessage() != null
                    ? e.getMessage().substring(0, Math.min(500, e.getMessage().length()))
                    : "publish failed");
                if (event.getAttempts() >= 10) {
                    event.setStatus("FAILED");
                    log.error("Outbox event {} failed permanently: {}", event.getId(), e.getMessage());
                } else {
                    log.warn("Outbox event {} publish failed (attempt {}): {}",
                        event.getId(), event.getAttempts(), e.getMessage());
                }
            }
            outboxEventRepository.save(event);
        }
    }

    @Transactional(readOnly = true)
    public List<OutboxEvent> listByStatus(String status) {
        String s = status != null ? status.trim().toUpperCase() : "FAILED";
        return outboxEventRepository.findByStatusOrderByCreatedAtDesc(s);
    }

    @Transactional(readOnly = true)
    public Map<String, Long> statusCounts() {
        Map<String, Long> counts = new java.util.LinkedHashMap<>();
        counts.put("PENDING", outboxEventRepository.countByStatus("PENDING"));
        counts.put("SENT", outboxEventRepository.countByStatus("SENT"));
        counts.put("FAILED", outboxEventRepository.countByStatus("FAILED"));
        return counts;
    }

    @Transactional
    public OutboxEvent retry(Long id) {
        OutboxEvent event = outboxEventRepository.findById(id)
            .orElseThrow(() -> new RuntimeException("Outbox event not found: " + id));
        if (!"FAILED".equals(event.getStatus()) && !"PENDING".equals(event.getStatus())) {
            throw new RuntimeException("Only FAILED or PENDING events can be retried");
        }
        event.setStatus("PENDING");
        event.setAttempts(0);
        event.setLastError(null);
        return outboxEventRepository.save(event);
    }
}
