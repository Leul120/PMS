package com.procurement.inventoryservice.service;

import com.procurement.inventoryservice.domain.ReferenceType;
import com.procurement.inventoryservice.dto.KitBomRequest;
import com.procurement.inventoryservice.dto.KitComponentRequest;
import com.procurement.inventoryservice.entity.InventoryItem;
import com.procurement.inventoryservice.entity.KitComponent;
import com.procurement.inventoryservice.repository.InventoryRepository;
import com.procurement.inventoryservice.repository.KitComponentRepository;
import com.procurement.inventoryservice.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class KitBomService {

    private final KitComponentRepository kitComponentRepository;
    private final InventoryRepository inventoryRepository;
    private final MovementService movementService;

    @Transactional(readOnly = true)
    public List<KitComponent> getBom(Long kitItemId) {
        Long tenantId = TenantContext.requireCurrentTenant();
        return kitComponentRepository.findByTenantIdAndKitItemId(tenantId, kitItemId);
    }

    @Transactional
    public List<KitComponent> replaceBom(KitBomRequest request) {
        Long tenantId = TenantContext.requireCurrentTenant();
        InventoryItem kit = inventoryRepository.findById(request.getKitItemId())
            .orElseThrow(() -> new RuntimeException("Kit item not found: " + request.getKitItemId()));
        if (!tenantId.equals(kit.getTenantId())) {
            throw new RuntimeException("Kit item not found: " + request.getKitItemId());
        }
        if (kit.getItemType() == null || !"KIT".equalsIgnoreCase(kit.getItemType())) {
            kit.setItemType("KIT");
            inventoryRepository.save(kit);
        }

        kitComponentRepository.deleteByTenantIdAndKitItemId(tenantId, kit.getId());
        List<KitComponent> saved = new ArrayList<>();
        for (KitComponentRequest line : request.getComponents()) {
            InventoryItem component = inventoryRepository
                .findByTenantIdAndItemCode(tenantId, line.getComponentItemCode().trim())
                .orElseThrow(() -> new RuntimeException("Component not found: " + line.getComponentItemCode()));
            if (component.getId().equals(kit.getId())) {
                throw new RuntimeException("Kit cannot contain itself as a component");
            }
            KitComponent row = new KitComponent();
            row.setTenantId(tenantId);
            row.setKitItemId(kit.getId());
            row.setKitItemCode(kit.getItemCode());
            row.setComponentItemId(component.getId());
            row.setComponentItemCode(component.getItemCode());
            row.setQuantityPerKit(line.getQuantityPerKit());
            row.setNotes(line.getNotes());
            saved.add(kitComponentRepository.save(row));
        }
        return saved;
    }

    /**
     * Assemble kits: consume BOM components and increase kit on-hand.
     */
    @Transactional
    public InventoryItem assemble(Long kitItemId, int kitQuantity, Long userId) {
        if (kitQuantity <= 0) throw new RuntimeException("Assemble quantity must be positive");
        Long tenantId = TenantContext.requireCurrentTenant();
        InventoryItem kit = inventoryRepository.findById(kitItemId)
            .orElseThrow(() -> new RuntimeException("Kit item not found: " + kitItemId));
        List<KitComponent> bom = kitComponentRepository.findByTenantIdAndKitItemId(tenantId, kitItemId);
        if (bom.isEmpty()) {
            throw new RuntimeException("No BOM defined for kit " + kit.getItemCode());
        }
        for (KitComponent line : bom) {
            InventoryItem component = inventoryRepository.findById(line.getComponentItemId())
                .orElseThrow(() -> new RuntimeException("Component missing: " + line.getComponentItemCode()));
            int need = line.getQuantityPerKit() * kitQuantity;
            movementService.issue(component, need, "KIT_ASSEMBLE",
                "Assembled into " + kitQuantity + " × " + kit.getItemCode(),
                kit.getLocationId(), userId, ReferenceType.MANUAL.name(), kitItemId);
        }
        movementService.receive(kit, kitQuantity, "KIT_ASSEMBLE",
            "Assembled from BOM", kit.getLocationId(), userId, ReferenceType.MANUAL.name(), kitItemId, null, null);
        return kit;
    }

    /**
     * When issuing a KIT, also issue each BOM component (explode).
     * Returns true if explode was applied.
     */
    @Transactional
    public boolean explodeOnIssue(InventoryItem kit, int kitQuantity, Long locationId, Long userId,
                                  String referenceType, Long referenceId) {
        if (kit.getItemType() == null || !"KIT".equalsIgnoreCase(kit.getItemType())) {
            return false;
        }
        List<KitComponent> bom = kitComponentRepository.findByTenantIdAndKitItemId(kit.getTenantId(), kit.getId());
        if (bom.isEmpty()) {
            log.warn("KIT {} has no BOM — issuing kit header only", kit.getItemCode());
            return false;
        }
        for (KitComponent line : bom) {
            InventoryItem component = inventoryRepository.findById(line.getComponentItemId())
                .orElseThrow(() -> new RuntimeException("Component missing: " + line.getComponentItemCode()));
            int need = line.getQuantityPerKit() * kitQuantity;
            movementService.issue(component, need, "KIT_EXPLODE",
                "Exploded from kit issue " + kit.getItemCode(),
                locationId != null ? locationId : component.getLocationId(),
                userId, referenceType, referenceId);
        }
        return true;
    }
}
