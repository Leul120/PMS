package com.procurement.procurementservice.service;

import com.procurement.procurementservice.dto.*;
import com.procurement.procurementservice.entity.PunchoutCartLine;
import com.procurement.procurementservice.entity.PunchoutCatalogItem;
import com.procurement.procurementservice.entity.PunchoutSession;
import com.procurement.procurementservice.infrastructure.client.InventoryClient;
import com.procurement.procurementservice.repository.PunchoutCartLineRepository;
import com.procurement.procurementservice.repository.PunchoutCatalogItemRepository;
import com.procurement.procurementservice.repository.PunchoutSessionRepository;
import com.procurement.procurementservice.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class PunchoutService {

    private final PunchoutSessionRepository sessionRepository;
    private final PunchoutCartLineRepository cartLineRepository;
    private final PunchoutCatalogItemRepository catalogItemRepository;
    private final RequisitionService requisitionService;
    private final PunchoutCxmlParser cxmlParser;
    private final PunchoutCxmlBuilder cxmlBuilder;
    private final InventoryClient inventoryClient;
    private final PunchoutSupplierConnectionService supplierConnectionService;

    @Value("${app.frontend-url:http://localhost:3000}")
    private String frontendUrl;

    @Value("${app.public-api-url:http://localhost:8080}")
    private String publicApiUrl;

    @Transactional
    public PunchoutSetupResponse setup(PunchoutSetupRequest request, Long buyerUserId) {
        Long tenantId = TenantContext.requireCurrentTenant();
        String mode = normalizeMode(request != null ? request.getMode() : null);

        PunchoutSession session = new PunchoutSession();
        session.setTenantId(tenantId);
        session.setBuyerUserId(buyerUserId);
        session.setSessionToken(UUID.randomUUID().toString().replace("-", "")
            + UUID.randomUUID().toString().replace("-", "").substring(0, 16));
        session.setStatus("OPEN");
        session.setMode(mode);
        session.setReturnUrl(blankToNull(request != null ? request.getReturnUrl() : null));
        session.setDepartment(request != null && StringUtils.hasText(request.getDepartment())
            ? request.getDepartment().trim() : "Punchout");
        session.setCostCenter(blankToNull(request != null ? request.getCostCenter() : null));
        session.setGlAccount(blankToNull(request != null ? request.getGlAccount() : null));
        session.setCurrency(request != null && StringUtils.hasText(request.getCurrency())
            ? request.getCurrency().trim().toUpperCase() : "USD");
        session.setBuyerCookie(request != null && StringUtils.hasText(request.getBuyerCookie())
            ? request.getBuyerCookie().trim()
            : session.getSessionToken());
        session.setExpiresAt(LocalDateTime.now().plusMinutes(60));
        session.setCreatedAt(LocalDateTime.now());
        session = sessionRepository.save(session);

        if ("EXTERNAL".equals(mode)) {
            return setupExternal(session, request);
        }

        snapshotCatalog(session);
        String punchoutUrl = frontendUrl.replaceAll("/$", "") + "/punchout/" + session.getSessionToken();
        log.info("Hosted punchout session {} opened for tenant {} buyer {}", session.getId(), tenantId, buyerUserId);
        return PunchoutSetupResponse.builder()
            .sessionId(session.getId())
            .sessionToken(session.getSessionToken())
            .punchoutUrl(punchoutUrl)
            .expiresAt(session.getExpiresAt())
            .mode("HOSTED")
            .stub(false)
            .build();
    }

    private PunchoutSetupResponse setupExternal(PunchoutSession session, PunchoutSetupRequest request) {
        var connOpt = supplierConnectionService.findEntity();
        if (connOpt.isEmpty() || !connOpt.get().isEnabled()) {
            throw new RuntimeException("Enable a punchout supplier connection in Settings → Integrations first");
        }
        var conn = connOpt.get();
        if (request != null && request.getConnectionId() != null
                && !request.getConnectionId().equals(conn.getId())) {
            throw new RuntimeException("Punchout connection id does not match the tenant connection");
        }
        session.setConnectionId(conn.getId());

        String browserFormPost = publicApiUrl.replaceAll("/$", "")
            + "/api/procurement/punchout/cxml/orderMessage";
        String cxml = cxmlBuilder.buildSetupRequest(conn, session, browserFormPost, null);
        session.setSetupCxml(cxml);
        sessionRepository.save(session);

        boolean stub = "STUB".equalsIgnoreCase(conn.getDeliveryMode())
            || !StringUtils.hasText(conn.getSupplierPunchoutUrl());
        String punchoutUrl = frontendUrl.replaceAll("/$", "")
            + "/punchout/launch/" + session.getSessionToken();

        log.info("External punchout session {} opened (stub={}) for tenant {}",
            session.getId(), stub, session.getTenantId());
        return PunchoutSetupResponse.builder()
            .sessionId(session.getId())
            .sessionToken(session.getSessionToken())
            .punchoutUrl(punchoutUrl)
            .expiresAt(session.getExpiresAt())
            .mode("EXTERNAL")
            .supplierPunchoutUrl(conn.getSupplierPunchoutUrl())
            .setupCxml(cxml)
            .stub(stub)
            .browserFormPostUrl(browserFormPost)
            .build();
    }

    @Transactional(readOnly = true)
    public PunchoutLaunchResponse launchPayload(String sessionToken) {
        PunchoutSession session = requireOpenSession(sessionToken);
        TenantContext.setCurrentTenant(session.getTenantId());
        try {
            boolean external = "EXTERNAL".equalsIgnoreCase(session.getMode());
            boolean stub = true;
            String supplierUrl = null;
            if (external && session.getConnectionId() != null) {
                var conn = supplierConnectionService.findEntityForTenant(session.getTenantId()).orElse(null);
                if (conn != null) {
                    stub = "STUB".equalsIgnoreCase(conn.getDeliveryMode())
                        || !StringUtils.hasText(conn.getSupplierPunchoutUrl());
                    supplierUrl = conn.getSupplierPunchoutUrl();
                }
            }
            String browserFormPost = publicApiUrl.replaceAll("/$", "")
                + "/api/procurement/punchout/cxml/orderMessage";
            return PunchoutLaunchResponse.builder()
                .sessionToken(session.getSessionToken())
                .mode(session.getMode() != null ? session.getMode() : "HOSTED")
                .stub(stub || !external)
                .supplierPunchoutUrl(supplierUrl)
                .setupCxml(session.getSetupCxml())
                .browserFormPostUrl(browserFormPost)
                .returnUrl(session.getReturnUrl())
                .build();
        } finally {
            TenantContext.clear();
        }
    }

    @Transactional(readOnly = true)
    public PunchoutSessionResponse getSession(Long sessionId) {
        Long tenantId = TenantContext.requireCurrentTenant();
        PunchoutSession session = sessionRepository.findByIdAndTenantId(sessionId, tenantId)
            .orElseThrow(() -> new RuntimeException("Punchout session not found"));
        List<PunchoutCatalogItemResponse> cart = cartLineRepository.findBySessionIdOrderByIdAsc(sessionId).stream()
            .map(this::lineToCatalogPreview)
            .collect(Collectors.toList());
        return PunchoutSessionResponse.builder()
            .sessionId(session.getId())
            .status(session.getStatus())
            .expiresAt(session.getExpiresAt())
            .draftRequisitionId(session.getDraftRequisitionId())
            .department(session.getDepartment())
            .currency(session.getCurrency())
            .cartPreview(cart)
            .build();
    }

    @Transactional(readOnly = true)
    public List<PunchoutCatalogItemResponse> catalog(String sessionToken) {
        PunchoutSession session = requireOpenSession(sessionToken);
        TenantContext.setCurrentTenant(session.getTenantId());
        try {
            List<PunchoutCatalogItem> snap = catalogItemRepository.findBySessionIdOrderByNameAsc(session.getId());
            if (!snap.isEmpty()) {
                return snap.stream().map(this::catalogEntityToResponse).collect(Collectors.toList());
            }
            return demoCatalog(session.getCurrency());
        } finally {
            TenantContext.clear();
        }
    }

    private void snapshotCatalog(PunchoutSession session) {
        catalogItemRepository.deleteBySessionId(session.getId());
        List<Map<String, Object>> items;
        try {
            items = inventoryClient.listItems(0, 200);
        } catch (Exception e) {
            log.warn("Inventory snapshot failed for punchout {}: {}", session.getId(), e.getMessage());
            items = List.of();
        }
        if (items == null || items.isEmpty()) {
            for (PunchoutCatalogItemResponse demo : demoCatalog(session.getCurrency())) {
                catalogItemRepository.save(fromCatalogResponse(session, demo));
            }
            return;
        }
        for (Map<String, Object> raw : items) {
            PunchoutCatalogItem row = new PunchoutCatalogItem();
            row.setTenantId(session.getTenantId());
            row.setSessionId(session.getId());
            row.setInventoryItemId(toLong(raw.get("id")));
            String code = str(raw.get("itemCode"));
            row.setSupplierPartId(code != null ? code : "INV-" + raw.get("id"));
            row.setName(str(raw.get("name")) != null ? str(raw.get("name")) : row.getSupplierPartId());
            row.setDescription(str(raw.get("description")));
            String unit = str(raw.get("unit"));
            if (unit == null) unit = str(raw.get("baseUom"));
            row.setUnit(unit != null ? unit : "EA");
            BigDecimal price = toDecimal(raw.get("averageUnitCost"));
            row.setUnitPrice(price != null && price.compareTo(BigDecimal.ZERO) > 0 ? price : BigDecimal.ONE);
            row.setCurrency(session.getCurrency());
            row.setCategory(str(raw.get("category")));
            catalogItemRepository.save(row);
        }
        log.info("Snapshotted {} inventory items for punchout session {}", items.size(), session.getId());
    }

    private PunchoutCatalogItem fromCatalogResponse(PunchoutSession session, PunchoutCatalogItemResponse demo) {
        PunchoutCatalogItem row = new PunchoutCatalogItem();
        row.setTenantId(session.getTenantId());
        row.setSessionId(session.getId());
        row.setInventoryItemId(demo.getInventoryItemId());
        row.setSupplierPartId(demo.getSupplierPartId());
        row.setName(demo.getName());
        row.setDescription(demo.getDescription());
        row.setUnit(demo.getUnit());
        row.setUnitPrice(demo.getUnitPrice());
        row.setCurrency(demo.getCurrency());
        row.setCategory(demo.getCategory());
        return row;
    }

    private PunchoutCatalogItemResponse catalogEntityToResponse(PunchoutCatalogItem item) {
        return PunchoutCatalogItemResponse.builder()
            .supplierPartId(item.getSupplierPartId())
            .name(item.getName())
            .description(item.getDescription())
            .unit(item.getUnit())
            .unitPrice(item.getUnitPrice())
            .currency(item.getCurrency())
            .category(item.getCategory())
            .inventoryItemId(item.getInventoryItemId())
            .build();
    }

    private static Long toLong(Object o) {
        if (o == null) return null;
        if (o instanceof Number n) return n.longValue();
        try { return Long.parseLong(o.toString()); } catch (Exception e) { return null; }
    }

    private static BigDecimal toDecimal(Object o) {
        if (o == null) return null;
        if (o instanceof BigDecimal bd) return bd;
        if (o instanceof Number n) return BigDecimal.valueOf(n.doubleValue());
        try { return new BigDecimal(o.toString()); } catch (Exception e) { return null; }
    }

    private static String str(Object o) {
        return o != null ? o.toString().trim() : null;
    }

    @Transactional
    public List<PunchoutCatalogItemResponse> saveCart(String sessionToken, List<PunchoutOrderMessageRequest.Line> lines) {
        PunchoutSession session = requireOpenSession(sessionToken);
        TenantContext.setCurrentTenant(session.getTenantId());
        try {
            cartLineRepository.deleteBySessionId(session.getId());
            if (lines != null) {
                for (PunchoutOrderMessageRequest.Line line : lines) {
                    if (line.getQuantity() == null || line.getQuantity() <= 0) continue;
                    PunchoutCartLine cart = toCartLine(session, line);
                    cartLineRepository.save(cart);
                }
            }
            return cartLineRepository.findBySessionIdOrderByIdAsc(session.getId()).stream()
                .map(this::lineToCatalogPreview)
                .collect(Collectors.toList());
        } finally {
            TenantContext.clear();
        }
    }

    @Transactional
    public PunchoutOrderMessageResponse submitOrderMessage(PunchoutOrderMessageRequest request) {
        PunchoutSession session = requireOpenSession(request.getSessionToken());
        TenantContext.setCurrentTenant(session.getTenantId());
        try {
            List<PunchoutOrderMessageRequest.Line> lines = request.getLines();
            if (lines == null || lines.isEmpty()) {
                throw new RuntimeException("Order message requires at least one line");
            }

            cartLineRepository.deleteBySessionId(session.getId());
            BigDecimal total = BigDecimal.ZERO;
            List<RequisitionItemRequest> items = new ArrayList<>();
            for (PunchoutOrderMessageRequest.Line line : lines) {
                int qty = line.getQuantity() != null && line.getQuantity() > 0 ? line.getQuantity() : 1;
                BigDecimal price = line.getUnitPrice() != null ? line.getUnitPrice() : BigDecimal.ZERO;
                PunchoutCartLine cart = toCartLine(session, line);
                cart.setQuantity(qty);
                cart.setUnitPrice(price);
                cartLineRepository.save(cart);

                RequisitionItemRequest item = new RequisitionItemRequest();
                item.setItemCode(StringUtils.hasText(line.getSupplierPartId()) ? line.getSupplierPartId() : "PUNCHOUT");
                item.setItemName(StringUtils.hasText(line.getItemName())
                    ? line.getItemName()
                    : (StringUtils.hasText(line.getDescription()) ? line.getDescription() : item.getItemCode()));
                item.setDescription(line.getDescription());
                item.setQuantity(qty);
                item.setUnit(StringUtils.hasText(line.getUnit()) ? line.getUnit() : "EA");
                item.setEstimatedUnitPrice(price);
                item.setCategory(StringUtils.hasText(line.getCategory()) ? line.getCategory() : "Punchout");
                item.setInventoryItemId(line.getInventoryItemId());
                items.add(item);
                total = total.add(price.multiply(BigDecimal.valueOf(qty)));
            }

            RequisitionRequest req = new RequisitionRequest();
            req.setDepartment(session.getDepartment() != null ? session.getDepartment() : "Punchout");
            req.setJustification("Created via punchout catalog session " + session.getId());
            req.setEstimatedBudget(total);
            req.setCostCenter(session.getCostCenter());
            req.setGlAccount(session.getGlAccount());
            req.setCurrency(StringUtils.hasText(request.getCurrency())
                ? request.getCurrency().trim().toUpperCase()
                : session.getCurrency());
            req.setItems(items);

            RequisitionResponse created = requisitionService.createRequisition(req, session.getBuyerUserId());

            session.setStatus("SUBMITTED");
            session.setDraftRequisitionId(created.getRequisitionId());
            session.setSubmittedAt(LocalDateTime.now());
            if (StringUtils.hasText(request.getBuyerCookie())) {
                session.setBuyerCookie(request.getBuyerCookie());
            }
            sessionRepository.save(session);

            String redirect = session.getReturnUrl();
            if (!StringUtils.hasText(redirect)) {
                redirect = frontendUrl.replaceAll("/$", "") + "/requisitions";
            }
            if (redirect.contains("?")) {
                redirect = redirect + "&requisitionId=" + created.getRequisitionId();
            } else {
                redirect = redirect + "?requisitionId=" + created.getRequisitionId();
            }

            log.info("Punchout session {} → draft PR {}", session.getId(), created.getRequisitionId());
            return PunchoutOrderMessageResponse.builder()
                .sessionId(session.getId())
                .requisitionId(created.getRequisitionId())
                .requisitionNumber(created.getRequisitionNumber())
                .redirectUrl(redirect)
                .status("SUBMITTED")
                .build();
        } finally {
            TenantContext.clear();
        }
    }

    @Transactional
    public PunchoutOrderMessageResponse submitCxml(String xmlBody) {
        PunchoutOrderMessageRequest parsed = cxmlParser.parse(xmlBody);
        // Soft-validate shared secret when the session is EXTERNAL and a secret is configured.
        try {
            PunchoutSession session = sessionRepository.findBySessionToken(
                parsed.getSessionToken() != null ? parsed.getSessionToken().trim() : "")
                .orElse(null);
            if (session != null && "EXTERNAL".equalsIgnoreCase(session.getMode())) {
                var conn = supplierConnectionService.findEntityForTenant(session.getTenantId()).orElse(null);
                if (conn != null && StringUtils.hasText(conn.getSharedSecret())) {
                    String inbound = cxmlBuilder.extractSharedSecret(xmlBody);
                    if (StringUtils.hasText(inbound) && !conn.getSharedSecret().equals(inbound)) {
                        throw new RuntimeException("cXML SharedSecret does not match punchout connection");
                    }
                }
            }
        } catch (RuntimeException e) {
            if (e.getMessage() != null && e.getMessage().contains("SharedSecret")) throw e;
            log.debug("Punchout secret check skipped: {}", e.getMessage());
        }
        return submitOrderMessage(parsed);
    }

    private String normalizeMode(String mode) {
        if (!StringUtils.hasText(mode)) return "HOSTED";
        String m = mode.trim().toUpperCase();
        if ("EXTERNAL".equals(m) || "HOSTED".equals(m)) return m;
        throw new RuntimeException("mode must be HOSTED or EXTERNAL");
    }

    private PunchoutSession requireOpenSession(String sessionToken) {
        if (!StringUtils.hasText(sessionToken)) {
            throw new RuntimeException("sessionToken is required");
        }
        PunchoutSession session = sessionRepository.findBySessionToken(sessionToken.trim())
            .orElseThrow(() -> new RuntimeException("Invalid punchout session"));
        if ("SUBMITTED".equals(session.getStatus())) {
            throw new RuntimeException("Punchout session already submitted");
        }
        if ("CANCELLED".equals(session.getStatus()) || "EXPIRED".equals(session.getStatus())) {
            throw new RuntimeException("Punchout session is " + session.getStatus());
        }
        if (session.getExpiresAt() != null && LocalDateTime.now().isAfter(session.getExpiresAt())) {
            session.setStatus("EXPIRED");
            sessionRepository.save(session);
            throw new RuntimeException("Punchout session expired");
        }
        return session;
    }

    private PunchoutCartLine toCartLine(PunchoutSession session, PunchoutOrderMessageRequest.Line line) {
        PunchoutCartLine cart = new PunchoutCartLine();
        cart.setTenantId(session.getTenantId());
        cart.setSessionId(session.getId());
        cart.setInventoryItemId(line.getInventoryItemId());
        cart.setSupplierPartId(line.getSupplierPartId());
        cart.setItemName(line.getItemName());
        cart.setDescription(line.getDescription());
        cart.setQuantity(line.getQuantity() != null ? line.getQuantity() : 1);
        cart.setUnit(StringUtils.hasText(line.getUnit()) ? line.getUnit() : "EA");
        cart.setUnitPrice(line.getUnitPrice() != null ? line.getUnitPrice() : BigDecimal.ZERO);
        cart.setCurrency(session.getCurrency());
        cart.setCategory(line.getCategory());
        return cart;
    }

    private PunchoutCatalogItemResponse lineToCatalogPreview(PunchoutCartLine line) {
        return PunchoutCatalogItemResponse.builder()
            .supplierPartId(line.getSupplierPartId())
            .name(line.getItemName())
            .description(line.getDescription())
            .unit(line.getUnit())
            .unitPrice(line.getUnitPrice())
            .currency(line.getCurrency())
            .category(line.getCategory())
            .inventoryItemId(line.getInventoryItemId())
            .build();
    }

    /** Hosted catalog stub — always available without inventory service. */
    private List<PunchoutCatalogItemResponse> demoCatalog(String currency) {
        String ccy = StringUtils.hasText(currency) ? currency : "USD";
        return List.of(
            PunchoutCatalogItemResponse.builder()
                .supplierPartId("CAT-LAPTOP-14")
                .name("Business Laptop 14\"")
                .description("Standard issue laptop for office staff")
                .unit("EA").unitPrice(new BigDecimal("1099.00")).currency(ccy).category("IT")
                .build(),
            PunchoutCatalogItemResponse.builder()
                .supplierPartId("CAT-MONITOR-27")
                .name("27\" LED Monitor")
                .description("Full HD office monitor")
                .unit("EA").unitPrice(new BigDecimal("249.00")).currency(ccy).category("IT")
                .build(),
            PunchoutCatalogItemResponse.builder()
                .supplierPartId("CAT-CHAIR-ERG")
                .name("Ergonomic Office Chair")
                .description("Adjustable lumbar support")
                .unit("EA").unitPrice(new BigDecimal("389.00")).currency(ccy).category("Facilities")
                .build(),
            PunchoutCatalogItemResponse.builder()
                .supplierPartId("CAT-PAPER-A4")
                .name("A4 Copy Paper (case)")
                .description("5000 sheets / case")
                .unit("CS").unitPrice(new BigDecimal("42.50")).currency(ccy).category("Stationery")
                .build(),
            PunchoutCatalogItemResponse.builder()
                .supplierPartId("CAT-TOOLKIT")
                .name("Maintenance Toolkit")
                .description("Basic facilities toolkit")
                .unit("EA").unitPrice(new BigDecimal("129.00")).currency(ccy).category("Facilities")
                .build()
        );
    }

    private static String blankToNull(String s) {
        return StringUtils.hasText(s) ? s.trim() : null;
    }
}
