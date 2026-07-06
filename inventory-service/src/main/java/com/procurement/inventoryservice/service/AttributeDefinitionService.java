package com.procurement.inventoryservice.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.procurement.inventoryservice.dto.AttributeDefinitionRequest;
import com.procurement.inventoryservice.entity.AttributeDefinition;
import com.procurement.inventoryservice.repository.AttributeDefinitionRepository;
import com.procurement.inventoryservice.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class AttributeDefinitionService {

    private final AttributeDefinitionRepository repository;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Transactional(readOnly = true)
    public List<AttributeDefinition> list(String entityType) {
        Long tenantId = TenantContext.requireCurrentTenant();
        if (entityType != null && !entityType.isBlank()) {
            return repository.findByTenantIdAndEntityType(tenantId, entityType.trim().toUpperCase());
        }
        return repository.findByTenantId(tenantId);
    }

    @Transactional
    public AttributeDefinition create(AttributeDefinitionRequest request) {
        Long tenantId = TenantContext.requireCurrentTenant();
        AttributeDefinition def = new AttributeDefinition();
        def.setTenantId(tenantId);
        def.setEntityType(request.getEntityType().trim().toUpperCase());
        def.setAttrKey(request.getAttrKey().trim());
        def.setLabel(request.getLabel() != null ? request.getLabel() : request.getAttrKey());
        def.setDataType(request.getDataType().trim().toUpperCase());
        def.setRequired(request.isRequired());
        def.setVisibleToRoles(request.getVisibleToRoles());
        def.setMinValue(request.getMinValue());
        def.setMaxValue(request.getMaxValue());
        def.setMinLength(request.getMinLength());
        def.setMaxLength(request.getMaxLength());
        def.setPattern(request.getPattern());
        def.setSortOrder(request.getSortOrder());
        if (request.getOptions() != null) {
            try {
                def.setOptionsJson(objectMapper.writeValueAsString(request.getOptions()));
            } catch (JsonProcessingException e) {
                throw new RuntimeException("Invalid options payload");
            }
        }
        return repository.save(def);
    }

    @Transactional
    public void delete(Long id) {
        Long tenantId = TenantContext.requireCurrentTenant();
        AttributeDefinition def = repository.findById(id)
            .orElseThrow(() -> new RuntimeException("Attribute definition not found: " + id));
        if (!tenantId.equals(def.getTenantId())) {
            throw new RuntimeException("Attribute definition not found: " + id);
        }
        repository.delete(def);
    }
}
