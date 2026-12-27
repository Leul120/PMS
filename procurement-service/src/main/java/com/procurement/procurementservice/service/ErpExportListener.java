package com.procurement.procurementservice.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.DltHandler;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.annotation.RetryableTopic;
import org.springframework.kafka.retrytopic.TopicSuffixingStrategy;
import org.springframework.retry.annotation.Backoff;
import org.springframework.stereotype.Service;

import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class ErpExportListener {

    private final ErpExportService erpExportService;

    @RetryableTopic(attempts = "3", backoff = @Backoff(delay = 2000, multiplier = 2.0),
        topicSuffixingStrategy = TopicSuffixingStrategy.SUFFIX_WITH_INDEX_VALUE)
    @KafkaListener(topics = ErpExportService.TOPIC, groupId = "procurement-erp-export-group")
    public void onErpPoExport(Map<String, Object> event) {
        erpExportService.deliver(event);
    }

    @DltHandler
    public void onDlt(Map<String, Object> event) {
        log.error("erp.po.export DLT: {}", event);
    }
}
