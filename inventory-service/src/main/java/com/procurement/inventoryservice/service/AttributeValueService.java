package com.procurement.inventoryservice.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.procurement.inventoryservice.domain.AttributeDataType;
import com.procurement.inventoryservice.domain.AttributeEntityType;
import com.procurement.inventoryservice.entity.AttributeDefinition;
import com.procurement.inventoryservice.entity.InventoryItem;
import com.procurement.inventoryservice.entity.Location;
import com.procurement.inventoryservice.exception.InventoryException;
import com.procurement.inventoryservice.repository.AttributeDefinitionRepository;
import com.procurement.inventoryservice.repository.InventoryRepository;
import com.procurement.inventoryservice.repository.LocationRepository;
import com.procurement.inventoryservice.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AttributeValueService {

    private final AttributeDefinitionRepository definitionRepository;
    private final InventoryRepository inventoryRepository;
    private final LocationRepository locationRepository;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Transactional(readOnly = true)
    public Map<String, Object> getItemAttributes(Long itemId) {
        InventoryItem item = requireItem(itemId);
        return parseJson(item.getAttributesJson());
    }

    @Transactional
    public Map<String, Object> setItemAttributes(Long itemId, Map<String, Object> values) {
        InventoryItem item = requireItem(itemId);
        Map<String, Object> sanitized = sanitize(AttributeEntityType.ITEM.name(), values, null);
        try {
            item.setAttributesJson(objectMapper.writeValueAsString(sanitized));
        } catch (Exception e) {
            throw new InventoryException("Failed to serialize attributes");
        }
        inventoryRepository.save(item);
        return sanitized;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getLocationAttributes(Long locationId) {
        Location loc = requireLocation(locationId);
        return parseJson(loc.getAttributesJson());
    }

    @Transactional
    public Map<String, Object> setLocationAttributes(Long locationId, Map<String, Object> values) {
        Location loc = requireLocation(locationId);
        Map<String, Object> sanitized = sanitize(AttributeEntityType.LOCATION.name(), values, null);
        try {
            loc.setAttributesJson(objectMapper.writeValueAsString(sanitized));
        } catch (Exception e) {
            throw new InventoryException("Failed to serialize attributes");
        }
        locationRepository.save(loc);
        return sanitized;
    }

    /** List definitions visible to the given role (null = all). */
    @Transactional(readOnly = true)
    public List<AttributeDefinition> listVisible(String entityType, String role) {
        Long tenantId = TenantContext.requireCurrentTenant();
        List<AttributeDefinition> defs = entityType != null && !entityType.isBlank()
            ? definitionRepository.findByTenantIdAndEntityType(tenantId, entityType.trim().toUpperCase(Locale.ROOT))
            : definitionRepository.findByTenantId(tenantId);
        if (role == null || role.isBlank()) return defs;
        return defs.stream().filter(d -> isVisibleToRole(d, role)).toList();
    }

    private Map<String, Object> sanitize(String entityType, Map<String, Object> values, String role) {
        Long tenantId = TenantContext.requireCurrentTenant();
        List<AttributeDefinition> defs = definitionRepository
            .findByTenantIdAndEntityType(tenantId, entityType);
        if (role != null && !role.isBlank()) {
            defs = defs.stream().filter(d -> isVisibleToRole(d, role)).toList();
        }

        Map<String, Object> sanitized = new LinkedHashMap<>();
        Map<String, AttributeDefinition> byKey = new LinkedHashMap<>();
        for (AttributeDefinition def : defs) {
            byKey.put(def.getAttrKey(), def);
        }

        if (values != null) {
            for (Map.Entry<String, Object> entry : values.entrySet()) {
                AttributeDefinition def = byKey.get(entry.getKey());
                if (def == null) {
                    throw new InventoryException("Unknown attribute: " + entry.getKey());
                }
                Object coerced = coerceAndValidate(def, entry.getValue());
                if (coerced != null) sanitized.put(def.getAttrKey(), coerced);
            }
        }

        for (AttributeDefinition def : defs) {
            if (def.isRequired() && !sanitized.containsKey(def.getAttrKey())) {
                throw new InventoryException("Required attribute missing: " + def.getAttrKey());
            }
        }
        return sanitized;
    }

    private boolean isVisibleToRole(AttributeDefinition def, String role) {
        if (def.getVisibleToRoles() == null || def.getVisibleToRoles().isBlank()) return true;
        Set<String> roles = Arrays.stream(def.getVisibleToRoles().split("[,;|]"))
            .map(String::trim)
            .filter(s -> !s.isEmpty())
            .map(s -> s.toUpperCase(Locale.ROOT))
            .collect(Collectors.toSet());
        return roles.isEmpty() || roles.contains(role.trim().toUpperCase(Locale.ROOT));
    }

    private Object coerceAndValidate(AttributeDefinition def, Object raw) {
        if (raw == null || (raw instanceof String s && s.isBlank())) {
            if (def.isRequired()) {
                throw new InventoryException("Required attribute missing: " + def.getAttrKey());
            }
            return null;
        }
        String type = def.getDataType() != null ? def.getDataType().toUpperCase(Locale.ROOT) : "STRING";
        try {
            return switch (AttributeDataType.valueOf(type)) {
                case STRING -> {
                    String s = String.valueOf(raw).trim();
                    if (def.getMinLength() != null && s.length() < def.getMinLength()) {
                        throw new InventoryException(def.getAttrKey() + " min length " + def.getMinLength());
                    }
                    if (def.getMaxLength() != null && s.length() > def.getMaxLength()) {
                        throw new InventoryException(def.getAttrKey() + " max length " + def.getMaxLength());
                    }
                    if (def.getPattern() != null && !def.getPattern().isBlank() && !s.matches(def.getPattern())) {
                        throw new InventoryException(def.getAttrKey() + " does not match pattern");
                    }
                    yield s;
                }
                case NUMBER -> {
                    double n = raw instanceof Number num ? num.doubleValue()
                        : Double.parseDouble(String.valueOf(raw).trim());
                    BigDecimal bd = BigDecimal.valueOf(n);
                    if (def.getMinValue() != null && bd.compareTo(def.getMinValue()) < 0) {
                        throw new InventoryException(def.getAttrKey() + " below min " + def.getMinValue());
                    }
                    if (def.getMaxValue() != null && bd.compareTo(def.getMaxValue()) > 0) {
                        throw new InventoryException(def.getAttrKey() + " above max " + def.getMaxValue());
                    }
                    yield n;
                }
                case BOOLEAN -> {
                    if (raw instanceof Boolean b) yield b;
                    String s = String.valueOf(raw).trim().toLowerCase(Locale.ROOT);
                    if (s.equals("true") || s.equals("1") || s.equals("yes")) yield true;
                    if (s.equals("false") || s.equals("0") || s.equals("no")) yield false;
                    throw new InventoryException("Invalid boolean for " + def.getAttrKey());
                }
                case DATE -> {
                    String s = String.valueOf(raw).trim();
                    LocalDate.parse(s);
                    yield s;
                }
                case SELECT -> {
                    String s = String.valueOf(raw).trim();
                    List<String> options = parseOptions(def.getOptionsJson());
                    if (!options.isEmpty() && options.stream().noneMatch(o -> o.equalsIgnoreCase(s))) {
                        throw new InventoryException(
                            "Invalid option for " + def.getAttrKey() + "; allowed: " + options);
                    }
                    yield s;
                }
            };
        } catch (IllegalArgumentException | DateTimeParseException e) {
            throw new InventoryException("Invalid value for attribute " + def.getAttrKey() + ": " + raw);
        }
    }

    private List<String> parseOptions(String optionsJson) {
        if (optionsJson == null || optionsJson.isBlank()) return List.of();
        try {
            return objectMapper.readValue(optionsJson, new TypeReference<>() {});
        } catch (Exception e) {
            return List.of();
        }
    }

    private Map<String, Object> parseJson(String json) {
        if (json == null || json.isBlank()) return new LinkedHashMap<>();
        try {
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (Exception e) {
            return new LinkedHashMap<>();
        }
    }

    private InventoryItem requireItem(Long itemId) {
        Long tenantId = TenantContext.requireCurrentTenant();
        InventoryItem item = inventoryRepository.findById(itemId)
            .orElseThrow(() -> new InventoryException("Item not found: " + itemId));
        if (!tenantId.equals(item.getTenantId())) {
            throw new InventoryException("Item not found: " + itemId);
        }
        return item;
    }

    private Location requireLocation(Long locationId) {
        Long tenantId = TenantContext.requireCurrentTenant();
        Location loc = locationRepository.findById(locationId)
            .orElseThrow(() -> new InventoryException("Location not found: " + locationId));
        if (!tenantId.equals(loc.getTenantId())) {
            throw new InventoryException("Location not found: " + locationId);
        }
        return loc;
    }
}
