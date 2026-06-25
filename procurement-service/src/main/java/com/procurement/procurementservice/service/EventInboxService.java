package com.procurement.procurementservice.service;

import com.procurement.procurementservice.entity.ProcessedEvent;
import com.procurement.procurementservice.repository.ProcessedEventRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
public class EventInboxService {

    private final ProcessedEventRepository processedEventRepository;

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
