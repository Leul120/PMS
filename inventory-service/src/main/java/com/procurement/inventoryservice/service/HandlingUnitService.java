package com.procurement.inventoryservice.service;

import com.procurement.inventoryservice.domain.HandlingUnitStatus;
import com.procurement.inventoryservice.domain.HandlingUnitType;
import com.procurement.inventoryservice.dto.HandlingUnitRequest;
import com.procurement.inventoryservice.entity.HandlingUnit;
import com.procurement.inventoryservice.exception.InventoryException;
import com.procurement.inventoryservice.repository.HandlingUnitRepository;
import com.procurement.inventoryservice.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;

@Service
@RequiredArgsConstructor
public class HandlingUnitService {

    private final HandlingUnitRepository handlingUnitRepository;

    @Transactional(readOnly = true)
    public List<HandlingUnit> list() {
        return handlingUnitRepository.findByTenantIdOrderByCreatedAtDesc(TenantContext.requireCurrentTenant());
    }

    @Transactional(readOnly = true)
    public HandlingUnit getByCode(String huCode) {
        Long tenantId = TenantContext.requireCurrentTenant();
        return handlingUnitRepository.findByTenantIdAndHuCode(tenantId, huCode.trim())
            .orElseThrow(() -> new InventoryException("HU not found: " + huCode));
    }

    @Transactional
    public HandlingUnit create(HandlingUnitRequest request) {
        Long tenantId = TenantContext.requireCurrentTenant();
        String code = request.getHuCode().trim();
        if (handlingUnitRepository.findByTenantIdAndHuCode(tenantId, code).isPresent()) {
            throw new InventoryException("HU already exists: " + code);
        }
        String type = request.getType() != null ? request.getType().trim().toUpperCase(Locale.ROOT) : "CARTON";
        try {
            HandlingUnitType.valueOf(type);
        } catch (IllegalArgumentException e) {
            throw new InventoryException("Invalid HU type: " + type);
        }
        HandlingUnit hu = new HandlingUnit();
        hu.setTenantId(tenantId);
        hu.setHuCode(code);
        hu.setType(type);
        hu.setStatus(HandlingUnitStatus.OPEN.name());
        hu.setLocationId(request.getLocationId());
        hu.setPackOrderId(request.getPackOrderId());
        hu.setParentHuId(request.getParentHuId());
        hu.setCarrierCode(request.getCarrierCode());
        hu.setTrackingNumber(request.getTrackingNumber());
        return handlingUnitRepository.save(hu);
    }

    @Transactional
    public HandlingUnit attachToPack(Long huId, Long packOrderId) {
        HandlingUnit hu = requireOwned(huId);
        hu.setPackOrderId(packOrderId);
        hu.setStatus(HandlingUnitStatus.IN_USE.name());
        return handlingUnitRepository.save(hu);
    }

    @Transactional
    public HandlingUnit markPacked(Long huId) {
        HandlingUnit hu = requireOwned(huId);
        hu.setStatus(HandlingUnitStatus.PACKED.name());
        return handlingUnitRepository.save(hu);
    }

    @Transactional
    public HandlingUnit ship(Long huId, String carrierCode, String trackingNumber) {
        HandlingUnit hu = requireOwned(huId);
        hu.setStatus(HandlingUnitStatus.SHIPPED.name());
        if (carrierCode != null) hu.setCarrierCode(carrierCode);
        if (trackingNumber != null) hu.setTrackingNumber(trackingNumber);
        hu.setClosedAt(LocalDateTime.now());
        return handlingUnitRepository.save(hu);
    }

    @Transactional
    public List<HandlingUnit> shipForPack(Long packOrderId, String carrierCode, String trackingNumber) {
        Long tenantId = TenantContext.requireCurrentTenant();
        List<HandlingUnit> hus = handlingUnitRepository.findByTenantIdAndPackOrderId(tenantId, packOrderId);
        for (HandlingUnit hu : hus) {
            hu.setStatus(HandlingUnitStatus.SHIPPED.name());
            if (carrierCode != null) hu.setCarrierCode(carrierCode);
            if (trackingNumber != null) hu.setTrackingNumber(trackingNumber);
            hu.setClosedAt(LocalDateTime.now());
            handlingUnitRepository.save(hu);
        }
        return hus;
    }

    private HandlingUnit requireOwned(Long id) {
        Long tenantId = TenantContext.requireCurrentTenant();
        return handlingUnitRepository.findByIdAndTenantId(id, tenantId)
            .orElseThrow(() -> new InventoryException("HU not found: " + id));
    }
}
