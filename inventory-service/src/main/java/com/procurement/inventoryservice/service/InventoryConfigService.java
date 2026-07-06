package com.procurement.inventoryservice.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.procurement.inventoryservice.dto.InventoryConfigRequest;
import com.procurement.inventoryservice.dto.InventoryConfigResponse;
import com.procurement.inventoryservice.entity.TenantInventoryConfig;
import com.procurement.inventoryservice.repository.TenantInventoryConfigRepository;
import com.procurement.inventoryservice.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collections;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class InventoryConfigService {

    public static final List<String> ALL_MODULES = List.of(
        "RESERVATIONS", "LOT_TRACKING", "SERIAL_TRACKING",
        "TRANSFERS", "CYCLE_COUNTS", "ATTRIBUTES", "KITS", "WAREHOUSE",
        "RETURNS", "REPORTS"
    );

    private static final String DEFAULT_MODULES_JSON =
        "[\"RESERVATIONS\",\"LOT_TRACKING\",\"SERIAL_TRACKING\",\"TRANSFERS\",\"CYCLE_COUNTS\","
            + "\"ATTRIBUTES\",\"KITS\",\"WAREHOUSE\",\"RETURNS\",\"REPORTS\"]";

    private final TenantInventoryConfigRepository configRepository;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Transactional
    public TenantInventoryConfig getOrCreate(Long tenantId) {
        return configRepository.findByTenantId(tenantId)
            .map(this::ensureNewModulesEnabled)
            .orElseGet(() -> {
                TenantInventoryConfig config = new TenantInventoryConfig();
                config.setTenantId(tenantId);
                config.setProfileCode("GENERAL");
                config.setEnabledModules(DEFAULT_MODULES_JSON);
                config.setAllowNegativeStock(false);
                config.setAutoReserveOnPoApproval(false);
                config.setTrackPurchaseSupplyOnPoApproval(true);
                config.setAutoReceiveOnDelivery(true);
                config.setLowStockStrategy("MIN_MAX");
                config.setValuationMethod("AVERAGE");
                config.setUiPreferencesJson("{}");
                log.info("Created default inventory config for tenant {}", tenantId);
                return configRepository.save(config);
            });
    }

    /** Append newly introduced modules so upgrades don't lock out existing tenants. */
    private TenantInventoryConfig ensureNewModulesEnabled(TenantInventoryConfig config) {
        List<String> modules = new java.util.ArrayList<>(parseModules(config.getEnabledModules()));
        boolean changed = false;
        for (String m : List.of("KITS", "WAREHOUSE", "RETURNS", "REPORTS")) {
            if (modules.stream().noneMatch(x -> x.equalsIgnoreCase(m))) {
                modules.add(m);
                changed = true;
            }
        }
        if (!changed) return config;
        try {
            config.setEnabledModules(objectMapper.writeValueAsString(modules));
            return configRepository.save(config);
        } catch (JsonProcessingException e) {
            return config;
        }
    }

    @Transactional
    public boolean isModuleEnabled(Long tenantId, String moduleKey) {
        TenantInventoryConfig config = getOrCreate(tenantId);
        return parseModules(config.getEnabledModules()).stream()
            .anyMatch(m -> m.equalsIgnoreCase(moduleKey));
    }

    @Transactional
    public boolean isModuleEnabled(String moduleKey) {
        return isModuleEnabled(TenantContext.requireCurrentTenant(), moduleKey);
    }

    @Transactional
    public InventoryConfigResponse getConfig() {
        Long tenantId = TenantContext.requireCurrentTenant();
        return toResponse(getOrCreate(tenantId));
    }

    @Transactional
    public InventoryConfigResponse updateConfig(InventoryConfigRequest request) {
        Long tenantId = TenantContext.requireCurrentTenant();
        TenantInventoryConfig config = getOrCreate(tenantId);
        if (request.getProfileCode() != null) config.setProfileCode(request.getProfileCode());
        if (request.getEnabledModules() != null) {
            try {
                config.setEnabledModules(objectMapper.writeValueAsString(request.getEnabledModules()));
            } catch (JsonProcessingException e) {
                throw new RuntimeException("Invalid enabledModules payload");
            }
        }
        if (request.getDefaultLocationId() != null) config.setDefaultLocationId(request.getDefaultLocationId());
        if (request.getAllowNegativeStock() != null) config.setAllowNegativeStock(request.getAllowNegativeStock());
        if (request.getAutoReserveOnPoApproval() != null) config.setAutoReserveOnPoApproval(request.getAutoReserveOnPoApproval());
        if (request.getTrackPurchaseSupplyOnPoApproval() != null) {
            config.setTrackPurchaseSupplyOnPoApproval(request.getTrackPurchaseSupplyOnPoApproval());
        }
        if (request.getAutoReceiveOnDelivery() != null) config.setAutoReceiveOnDelivery(request.getAutoReceiveOnDelivery());
        if (request.getLowStockStrategy() != null) config.setLowStockStrategy(request.getLowStockStrategy());
        if (request.getValuationMethod() != null) config.setValuationMethod(request.getValuationMethod());
        if (request.getUiPreferences() != null) {
            try {
                config.setUiPreferencesJson(objectMapper.writeValueAsString(request.getUiPreferences()));
            } catch (JsonProcessingException e) {
                throw new RuntimeException("Invalid uiPreferences payload");
            }
        }
        return toResponse(configRepository.save(config));
    }

    private InventoryConfigResponse toResponse(TenantInventoryConfig config) {
        return InventoryConfigResponse.builder()
            .id(config.getId())
            .tenantId(config.getTenantId())
            .profileCode(config.getProfileCode())
            .enabledModules(parseModules(config.getEnabledModules()))
            .defaultLocationId(config.getDefaultLocationId())
            .allowNegativeStock(config.isAllowNegativeStock())
            .autoReserveOnPoApproval(config.isAutoReserveOnPoApproval())
            .trackPurchaseSupplyOnPoApproval(config.isTrackPurchaseSupplyOnPoApproval())
            .autoReceiveOnDelivery(config.isAutoReceiveOnDelivery())
            .lowStockStrategy(config.getLowStockStrategy())
            .valuationMethod(config.getValuationMethod())
            .uiPreferences(parseUiPreferences(config.getUiPreferencesJson()))
            .build();
    }

    private List<String> parseModules(String json) {
        if (json == null || json.isBlank()) return List.of();
        try {
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (JsonProcessingException e) {
            log.warn("Could not parse enabledModules: {}", e.getMessage());
            return List.of();
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> parseUiPreferences(String json) {
        if (json == null || json.isBlank()) return Collections.emptyMap();
        try {
            return objectMapper.readValue(json, new TypeReference<Map<String, Object>>() {});
        } catch (JsonProcessingException e) {
            log.warn("Could not parse uiPreferencesJson: {}", e.getMessage());
            return Collections.emptyMap();
        }
    }
}
