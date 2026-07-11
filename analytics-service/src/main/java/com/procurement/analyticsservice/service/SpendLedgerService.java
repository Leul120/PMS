package com.procurement.analyticsservice.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.procurement.analyticsservice.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Durable-ish spend ledger backed by Redis (analytics has no Postgres today).
 * Idempotent per poId within a tenant.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class SpendLedgerService {

    private static final String KEY_PREFIX = "spend:tenant:";

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    @KafkaListener(topics = "spend.committed", groupId = "analytics-service-group")
    public void onSpendCommitted(Map<String, Object> event) {
        if (event == null) return;
        Long tenantId = toLong(event.get("tenantId"));
        Long poId = toLong(event.get("poId"));
        if (tenantId == null || poId == null) {
            log.warn("spend.committed missing tenantId/poId — ignoring");
            return;
        }
        try {
            Map<String, Object> record = new LinkedHashMap<>();
            record.put("tenantId", tenantId);
            record.put("poId", poId);
            record.put("requisitionId", event.get("requisitionId"));
            record.put("contractId", event.get("contractId"));
            record.put("vendorId", event.get("vendorId"));
            record.put("amount", event.get("amount") != null ? event.get("amount") : event.get("totalAmount"));
            record.put("currency", event.getOrDefault("currency", "USD"));
            record.put("costCenter", event.get("costCenter"));
            record.put("glAccount", event.get("glAccount"));
            record.put("occurredAt", event.getOrDefault("occurredAt", LocalDateTime.now().toString()));
            String json = objectMapper.writeValueAsString(record);
            redisTemplate.opsForHash().put(KEY_PREFIX + tenantId, String.valueOf(poId), json);
            log.info("Spend committed recorded: tenant={} poId={}", tenantId, poId);
        } catch (JsonProcessingException e) {
            log.error("Failed to persist spend.committed: {}", e.getMessage());
        }
    }

    public Map<String, Object> historyForCurrentTenant() {
        Long tenantId = TenantContext.getCurrentTenant();
        if (tenantId == null) {
            return Map.of("records", List.of(), "totalCommitted", 0, "count", 0);
        }
        Map<Object, Object> raw = redisTemplate.opsForHash().entries(KEY_PREFIX + tenantId);
        List<Map<String, Object>> records = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO;
        Map<String, BigDecimal> byCostCenter = new HashMap<>();
        Map<String, BigDecimal> byVendor = new HashMap<>();

        for (Object val : raw.values()) {
            try {
                @SuppressWarnings("unchecked")
                Map<String, Object> row = objectMapper.readValue(val.toString(), Map.class);
                records.add(row);
                BigDecimal amt = toDecimal(row.get("amount"));
                total = total.add(amt);
                String cc = row.get("costCenter") != null ? row.get("costCenter").toString() : "UNASSIGNED";
                byCostCenter.merge(cc, amt, BigDecimal::add);
                String vid = row.get("vendorId") != null ? row.get("vendorId").toString() : "UNKNOWN";
                byVendor.merge(vid, amt, BigDecimal::add);
            } catch (Exception e) {
                log.warn("Skip corrupt spend record: {}", e.getMessage());
            }
        }
        records.sort((a, b) -> String.valueOf(b.get("occurredAt"))
            .compareTo(String.valueOf(a.get("occurredAt"))));

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("records", records);
        out.put("count", records.size());
        out.put("totalCommitted", total);
        out.put("byCostCenter", byCostCenter);
        out.put("byVendor", byVendor);
        return out;
    }

    private static Long toLong(Object o) {
        if (o == null) return null;
        if (o instanceof Number n) return n.longValue();
        try { return Long.parseLong(o.toString()); } catch (Exception e) { return null; }
    }

    private static BigDecimal toDecimal(Object o) {
        if (o == null) return BigDecimal.ZERO;
        try { return new BigDecimal(o.toString()); } catch (Exception e) { return BigDecimal.ZERO; }
    }
}
