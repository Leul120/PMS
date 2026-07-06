package com.procurement.inventoryservice.service;

import com.procurement.inventoryservice.dto.UomConversionRequest;
import com.procurement.inventoryservice.entity.InventoryItem;
import com.procurement.inventoryservice.entity.UomConversion;
import com.procurement.inventoryservice.repository.InventoryRepository;
import com.procurement.inventoryservice.repository.UomConversionRepository;
import com.procurement.inventoryservice.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

@Service
@RequiredArgsConstructor
public class UomConversionService {

    private final UomConversionRepository conversionRepository;
    private final InventoryRepository inventoryRepository;

    @Transactional(readOnly = true)
    public List<UomConversion> list(Long itemId) {
        Long tenantId = TenantContext.requireCurrentTenant();
        if (itemId != null) {
            return conversionRepository.findByTenantIdAndItemId(tenantId, itemId);
        }
        return conversionRepository.findByTenantId(tenantId);
    }

    @Transactional
    public UomConversion create(UomConversionRequest request) {
        Long tenantId = TenantContext.requireCurrentTenant();
        InventoryItem item = inventoryRepository.findById(request.getItemId())
            .orElseThrow(() -> new RuntimeException("Item not found: " + request.getItemId()));
        if (!tenantId.equals(item.getTenantId())) {
            throw new RuntimeException("Item not found: " + request.getItemId());
        }
        String from = request.getFromUom().trim().toUpperCase();
        String to = request.getToUom().trim().toUpperCase();
        if (from.equals(to)) {
            throw new RuntimeException("fromUom and toUom must differ");
        }
        if (conversionRepository.findByTenantIdAndItemIdAndFromUomAndToUom(tenantId, item.getId(), from, to).isPresent()) {
            throw new RuntimeException("Conversion already exists for " + from + " → " + to);
        }
        UomConversion conv = new UomConversion();
        conv.setTenantId(tenantId);
        conv.setItemId(item.getId());
        conv.setFromUom(from);
        conv.setToUom(to);
        conv.setFactor(request.getFactor());
        return conversionRepository.save(conv);
    }

    @Transactional
    public void delete(Long id) {
        Long tenantId = TenantContext.requireCurrentTenant();
        UomConversion conv = conversionRepository.findById(id)
            .orElseThrow(() -> new RuntimeException("UOM conversion not found: " + id));
        if (!tenantId.equals(conv.getTenantId())) {
            throw new RuntimeException("UOM conversion not found: " + id);
        }
        conversionRepository.delete(conv);
    }

    /**
     * Convert a quantity from an alternate UOM into the item's base UOM.
     * If uom is null/blank or matches base, returns quantity unchanged.
     */
    @Transactional(readOnly = true)
    public int toBaseQuantity(InventoryItem item, int quantity, String uom) {
        if (uom == null || uom.isBlank()) return quantity;
        String from = uom.trim().toUpperCase();
        String base = item.getBaseUom() != null ? item.getBaseUom().trim().toUpperCase()
            : (item.getUnit() != null ? item.getUnit().trim().toUpperCase() : null);
        if (base == null || from.equals(base)) return quantity;

        Long tenantId = item.getTenantId();
        return conversionRepository.findByTenantIdAndItemIdAndFromUomAndToUom(tenantId, item.getId(), from, base)
            .map(c -> c.getFactor().multiply(BigDecimal.valueOf(quantity))
                .setScale(0, RoundingMode.HALF_UP).intValueExact())
            .or(() -> conversionRepository.findByTenantIdAndItemIdAndFromUomAndToUom(tenantId, item.getId(), base, from)
                .map(c -> BigDecimal.valueOf(quantity)
                    .divide(c.getFactor(), 0, RoundingMode.HALF_UP).intValueExact()))
            .orElseThrow(() -> new RuntimeException(
                "No UOM conversion for item " + item.getItemCode() + " from " + from + " to " + base));
    }
}
