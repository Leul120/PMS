package com.procurement.procurementservice.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.procurement.procurementservice.dto.ErpExportJobResponse;
import com.procurement.procurementservice.entity.ErpConnection;
import com.procurement.procurementservice.entity.ErpExportJob;
import com.procurement.procurementservice.entity.PurchaseOrder;
import com.procurement.procurementservice.entity.PurchaseOrderLine;
import com.procurement.procurementservice.repository.ErpExportJobRepository;
import com.procurement.procurementservice.repository.PurchaseOrderRepository;
import com.procurement.procurementservice.tenant.TenantContext;
import com.procurement.procurementservice.workflow.PurchaseOrderStatus;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class ErpExportService {

    public static final String TOPIC = "erp.po.export";

    private final ErpExportJobRepository jobRepository;
    private final PurchaseOrderRepository poRepository;
    private final ErpConnectionService connectionService;
    private final OutboxService outboxService;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(10))
        .build();

    /**
     * Called after PO reaches APPROVED. Creates a job and enqueues Kafka when auto-export is on.
     */
    @Transactional
    public void enqueueOnApprove(PurchaseOrder po) {
        Optional<ErpConnection> connOpt = connectionService.findEntityForTenant(po.getTenantId());
        if (connOpt.isEmpty() || !connOpt.get().isEnabled() || !connOpt.get().isAutoExportOnApprove()) {
            createSkippedJob(po, connOpt.orElse(null), "ERP export disabled or not configured");
            return;
        }
        enqueueExport(po, connOpt.get(), false);
    }

    @Transactional
    public ErpExportJobResponse pushPo(Long poId) {
        Long tenantId = requireTenant();
        PurchaseOrder po = poRepository.findById(poId)
            .orElseThrow(() -> new RuntimeException("Purchase Order not found"));
        if (!PurchaseOrderStatus.APPROVED.equals(po.getStatus())
                && !PurchaseOrderStatus.ACKNOWLEDGED.equals(po.getStatus())
                && !PurchaseOrderStatus.ISSUED.equals(po.getStatus())
                && !PurchaseOrderStatus.PARTIALLY_RECEIVED.equals(po.getStatus())
                && !PurchaseOrderStatus.DELIVERED.equals(po.getStatus())) {
            throw new RuntimeException("PO must be approved (or later) before ERP export");
        }
        ErpConnection conn = connectionService.findEntity()
            .orElseThrow(() -> new RuntimeException("ERP connection not configured"));
        if (!conn.isEnabled()) {
            throw new RuntimeException("ERP connection is disabled — enable it in Settings → Integrations");
        }
        ErpExportJob job = enqueueExport(po, conn, true);
        return toResponse(job);
    }

    @Transactional(readOnly = true)
    public List<ErpExportJobResponse> listJobs(Long poId) {
        Long tenantId = requireTenant();
        List<ErpExportJob> jobs = poId != null
            ? jobRepository.findByTenantIdAndPoIdOrderByCreatedAtDesc(tenantId, poId)
            : jobRepository.findByTenantIdOrderByCreatedAtDesc(tenantId);
        return jobs.stream().limit(100).map(this::toResponse).collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public ErpExportJobResponse getJob(Long jobId) {
        ErpExportJob job = jobRepository.findById(jobId)
            .orElseThrow(() -> new RuntimeException("Export job not found"));
        return toResponse(job);
    }

    @Transactional(readOnly = true)
    public Optional<ErpExportJobResponse> latestForPo(Long poId) {
        Long tenantId = requireTenant();
        return jobRepository.findFirstByTenantIdAndPoIdOrderByCreatedAtDesc(tenantId, poId)
            .map(this::toResponse);
    }

    /**
     * Deliver a previously enqueued export (from Kafka listener).
     */
    @Transactional
    public void deliver(Map<String, Object> payload) {
        if (payload == null) return;
        Long tenantId = toLong(payload.get("tenantId"));
        Long poId = toLong(payload.get("poId"));
        String idempotencyKey = payload.get("idempotencyKey") != null
            ? payload.get("idempotencyKey").toString() : null;
        if (tenantId == null || poId == null) {
            log.warn("erp.po.export missing tenantId/poId");
            return;
        }

        TenantContext.setCurrentTenant(tenantId);
        try {
            ErpExportJob job = idempotencyKey != null
                ? jobRepository.findByIdempotencyKey(idempotencyKey).orElse(null)
                : null;
            if (job == null) {
                job = jobRepository.findFirstByTenantIdAndPoIdOrderByCreatedAtDesc(tenantId, poId)
                    .orElse(null);
            }
            if (job == null) {
                log.warn("No ERP export job for po {} tenant {}", poId, tenantId);
                return;
            }
            if ("SENT".equals(job.getStatus()) || "SKIPPED".equals(job.getStatus())) {
                return;
            }

            ErpConnection conn = connectionService.findEntityForTenant(tenantId).orElse(null);
            job.setAttemptCount(job.getAttemptCount() + 1);
            job.setUpdatedAt(LocalDateTime.now());

            if (conn == null || !conn.isEnabled()) {
                job.setStatus("SKIPPED");
                job.setLastError("Connection missing or disabled at delivery time");
                jobRepository.save(job);
                return;
            }

            try {
                DeliveryResult result = deliverPayload(conn, job.getPayloadJson());
                job.setResponseCode(result.code());
                job.setResponseBody(truncate(result.body(), 4000));
                if (result.ok()) {
                    job.setStatus("SENT");
                    job.setSentAt(LocalDateTime.now());
                    job.setLastError(null);
                } else {
                    job.setStatus("FAILED");
                    job.setLastError(truncate("HTTP " + result.code() + ": " + result.body(), 500));
                }
            } catch (Exception e) {
                job.setStatus("FAILED");
                job.setLastError(truncate(e.getMessage(), 500));
                log.error("ERP export failed for PO {}: {}", poId, e.getMessage());
            }
            jobRepository.save(job);
        } finally {
            TenantContext.clear();
        }
    }

    private ErpExportJob enqueueExport(PurchaseOrder po, ErpConnection conn, boolean forceNewKey) {
        Map<String, Object> payload = buildPayload(po);
        String version = forceNewKey
            ? String.valueOf(System.currentTimeMillis())
            : "1";
        String idem = po.getTenantId() + ":" + po.getPoId() + ":" + version;
        payload.put("idempotencyKey", idem);

        if (!forceNewKey) {
            Optional<ErpExportJob> existing = jobRepository.findByIdempotencyKey(idem);
            if (existing.isPresent()) {
                return existing.get();
            }
        }

        ErpExportJob job = new ErpExportJob();
        job.setTenantId(po.getTenantId());
        job.setPoId(po.getPoId());
        job.setConnectionId(conn.getId());
        job.setStatus("PENDING");
        job.setIdempotencyKey(idem);
        try {
            job.setPayloadJson(objectMapper.writeValueAsString(payload));
        } catch (JsonProcessingException e) {
            throw new RuntimeException("Failed to serialize ERP payload", e);
        }
        job.setCreatedAt(LocalDateTime.now());
        job.setUpdatedAt(LocalDateTime.now());
        job = jobRepository.save(job);

        outboxService.enqueue(TOPIC, String.valueOf(po.getPoId()), payload);
        log.info("ERP export enqueued for PO {} (job {})", po.getPoId(), job.getId());
        return job;
    }

    private void createSkippedJob(PurchaseOrder po, ErpConnection conn, String reason) {
        String idem = po.getTenantId() + ":" + po.getPoId() + ":skipped";
        if (jobRepository.findByIdempotencyKey(idem).isPresent()) return;
        Map<String, Object> payload = buildPayload(po);
        payload.put("idempotencyKey", idem);
        ErpExportJob job = new ErpExportJob();
        job.setTenantId(po.getTenantId());
        job.setPoId(po.getPoId());
        job.setConnectionId(conn != null ? conn.getId() : null);
        job.setStatus("SKIPPED");
        job.setLastError(reason);
        job.setIdempotencyKey(idem);
        try {
            job.setPayloadJson(objectMapper.writeValueAsString(payload));
        } catch (JsonProcessingException e) {
            job.setPayloadJson("{}");
        }
        jobRepository.save(job);
    }

    private Map<String, Object> buildPayload(PurchaseOrder po) {
        Map<String, Object> event = new LinkedHashMap<>();
        event.put("tenantId", po.getTenantId());
        event.put("poId", po.getPoId());
        event.put("poNumber", "PO-" + String.format("%06d", po.getPoId()));
        event.put("vendorId", po.getVendorId());
        event.put("totalAmount", po.getTotalAmount());
        event.put("currency", po.getCurrency() != null ? po.getCurrency() : "USD");
        event.put("costCenter", po.getCostCenter());
        event.put("glAccount", po.getGlAccount());
        event.put("contractId", po.getContractId());
        event.put("rfqId", po.getRfqId());
        event.put("requisitionId", po.getRequisitionId());
        event.put("approvedBy", po.getApprovedBy());
        event.put("approvedAt", po.getApprovalDate() != null ? po.getApprovalDate().toString() : null);
        event.put("status", po.getStatus());
        List<Map<String, Object>> lines = new ArrayList<>();
        if (po.getLines() != null) {
            for (PurchaseOrderLine line : po.getLines()) {
                Map<String, Object> l = new LinkedHashMap<>();
                l.put("lineNumber", line.getLineNumber());
                l.put("itemCode", line.getItemCode());
                l.put("itemName", line.getItemName());
                l.put("quantity", line.getQuantity());
                l.put("unit", line.getUnit());
                l.put("unitPrice", line.getUnitPrice());
                l.put("category", line.getCategory());
                l.put("inventoryItemId", line.getInventoryItemId());
                lines.add(l);
            }
        }
        event.put("lines", lines);
        event.put("occurredAt", LocalDateTime.now().toString());
        return event;
    }

    private DeliveryResult deliverPayload(ErpConnection conn, String payloadJson) throws Exception {
        if ("STUB".equalsIgnoreCase(conn.getDeliveryMode()) || !StringUtils.hasText(conn.getBaseUrl())) {
            log.info("ERP STUB delivery: {}", truncate(payloadJson, 500));
            return new DeliveryResult(true, 200, "stub:accepted");
        }

        String body = payloadJson;
        String contentType = "application/json";
        if ("CSV".equalsIgnoreCase(conn.getFormat())) {
            body = toCsv(payloadJson);
            contentType = "text/csv";
        }

        HttpRequest.Builder builder = HttpRequest.newBuilder()
            .uri(URI.create(conn.getBaseUrl().trim()))
            .timeout(Duration.ofSeconds(30))
            .header("Content-Type", contentType)
            .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8));
        connectionService.applyAuth(builder, conn);

        HttpResponse<String> response = httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofString());
        int code = response.statusCode();
        boolean ok = code >= 200 && code < 300;
        return new DeliveryResult(ok, code, response.body());
    }

    @SuppressWarnings("unchecked")
    private String toCsv(String payloadJson) throws JsonProcessingException {
        Map<String, Object> map = objectMapper.readValue(payloadJson, Map.class);
        StringBuilder sb = new StringBuilder();
        sb.append("poId,poNumber,vendorId,totalAmount,currency,costCenter,glAccount\n");
        sb.append(csv(map.get("poId"))).append(',')
            .append(csv(map.get("poNumber"))).append(',')
            .append(csv(map.get("vendorId"))).append(',')
            .append(csv(map.get("totalAmount"))).append(',')
            .append(csv(map.get("currency"))).append(',')
            .append(csv(map.get("costCenter"))).append(',')
            .append(csv(map.get("glAccount"))).append('\n');
        return sb.toString();
    }

    private static String csv(Object o) {
        if (o == null) return "";
        String s = o.toString().replace("\"", "\"\"");
        if (s.contains(",") || s.contains("\"")) return "\"" + s + "\"";
        return s;
    }

    private ErpExportJobResponse toResponse(ErpExportJob job) {
        return ErpExportJobResponse.builder()
            .id(job.getId())
            .poId(job.getPoId())
            .connectionId(job.getConnectionId())
            .status(job.getStatus())
            .responseCode(job.getResponseCode())
            .responseBody(job.getResponseBody())
            .attemptCount(job.getAttemptCount())
            .lastError(job.getLastError())
            .idempotencyKey(job.getIdempotencyKey())
            .createdAt(job.getCreatedAt())
            .sentAt(job.getSentAt())
            .build();
    }

    private Long requireTenant() {
        Long tenantId = TenantContext.getCurrentTenant();
        if (tenantId == null) throw new IllegalStateException("Tenant context is required");
        return tenantId;
    }

    private static Long toLong(Object o) {
        if (o == null) return null;
        if (o instanceof Number n) return n.longValue();
        try { return Long.parseLong(o.toString()); } catch (Exception e) { return null; }
    }

    private static String truncate(String s, int max) {
        if (s == null) return null;
        return s.length() <= max ? s : s.substring(0, max);
    }

    private record DeliveryResult(boolean ok, int code, String body) {}
}
