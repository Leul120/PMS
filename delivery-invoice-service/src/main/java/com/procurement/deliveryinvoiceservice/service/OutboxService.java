package com.procurement.deliveryinvoiceservice.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.procurement.deliveryinvoiceservice.entity.OutboxEvent;
import com.procurement.deliveryinvoiceservice.repository.OutboxEventRepository;
import com.procurement.deliveryinvoiceservice.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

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
        enqueueForTenant(tenantId != null ? tenantId : 0L, topic, messageKey, payload);
    }

    @Transactional
    public void enqueueForTenant(Long tenantId, String topic, String messageKey, Object payload) {
        OutboxEvent event = new OutboxEvent();
        event.setTenantId(tenantId);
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

    @Scheduled(fixedDelayString = "${delivery.outbox.poll-ms:2000}")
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
}
