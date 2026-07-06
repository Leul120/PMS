package com.procurement.inventoryservice.service;

import com.procurement.inventoryservice.entity.ProcessedEvent;
import com.procurement.inventoryservice.repository.ProcessedEventRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Idempotent Kafka consumer gate. Call {@link #tryBegin} at the start of a handler;
 * if false, the event was already processed — return without side effects.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class EventInboxService {

    private final ProcessedEventRepository processedEventRepository;

    /**
     * @return true if this is the first time seeing the key (caller should process);
     *         false if already processed (caller should skip).
     */
    @Transactional
    public boolean tryBegin(Long tenantId, String topic, String eventKey,
                            String aggregateType, Long aggregateId) {
        if (tenantId == null || eventKey == null || eventKey.isBlank()) {
            log.warn("Inbox skip: missing tenantId/eventKey for topic {}", topic);
            return false;
        }
        if (processedEventRepository.existsByTenantIdAndEventKey(tenantId, eventKey)) {
            log.info("Duplicate event ignored: tenant={} key={}", tenantId, eventKey);
            return false;
        }
        ProcessedEvent pe = new ProcessedEvent();
        pe.setTenantId(tenantId);
        pe.setTopic(topic);
        pe.setEventKey(eventKey);
        pe.setAggregateType(aggregateType);
        pe.setAggregateId(aggregateId);
        try {
            processedEventRepository.saveAndFlush(pe);
            return true;
        } catch (DataIntegrityViolationException e) {
            log.info("Duplicate event (race) ignored: tenant={} key={}", tenantId, eventKey);
            return false;
        }
    }

    public static String key(String topic, Long aggregateId) {
        return topic + ":" + aggregateId;
    }
}
