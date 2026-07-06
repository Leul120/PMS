package com.procurement.inventoryservice.config;

import com.procurement.inventoryservice.entity.*;
import com.procurement.inventoryservice.repository.*;
import com.procurement.inventoryservice.service.StockPositionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

@Component
@RequiredArgsConstructor
@Slf4j
public class DataInitializer implements CommandLineRunner {

    private final InventoryRepository inventoryRepository;
    private final LocationRepository locationRepository;
    private final TenantInventoryConfigRepository configRepository;
    private final ReasonCodeRepository reasonCodeRepository;
    private final AttributeDefinitionRepository attributeDefinitionRepository;
    private final UomConversionRepository uomConversionRepository;
    private final KitComponentRepository kitComponentRepository;
    private final StockPositionRepository stockPositionRepository;
    private final StockPositionService stockPositionService;

    @Override
    @Transactional
    public void run(String... args) {
        Long tenantId = 1L;
        Location main = ensureMainWarehouse(tenantId);
        ensureStaging(tenantId, main.getId());
        ensureConfig(tenantId, main.getId());
        ensureReasonCodes(tenantId);
        ensureAttributes(tenantId);

        if (inventoryRepository.count() > 0) {
            log.info("DataInitializer: inventory items already exist, skipping item seed.");
            ensureDemoUomAndKit(tenantId);
            backfillPositions(tenantId);
            backfillNullPositionVersions();
            return;
        }
        seedInventoryItems(main.getId());
        ensureDemoUomAndKit(tenantId);
        backfillPositions(tenantId);
        backfillNullPositionVersions();
        log.info("DataInitializer: inventory-service seed data loaded.");
    }

    /** Rows created before @Version existed have NULL version → Hibernate NPE on update. */
    private void backfillNullPositionVersions() {
        int fixed = stockPositionRepository.backfillNullVersions();
        if (fixed > 0) {
            log.info("DataInitializer: backfilled version=0 on {} stock_positions", fixed);
        }
    }

    private Location ensureMainWarehouse(Long tenantId) {
        return locationRepository.findByTenantIdAndCode(tenantId, "MAIN").orElseGet(() -> {
            Location loc = new Location();
            loc.setTenantId(tenantId);
            loc.setCode("MAIN");
            loc.setName("Main Warehouse");
            loc.setType("WAREHOUSE");
            loc.setActive(true);
            loc.setTimezone("UTC");
            return locationRepository.save(loc);
        });
    }

    private void ensureStaging(Long tenantId, Long mainId) {
        locationRepository.findByTenantIdAndCode(tenantId, "STAGING").orElseGet(() -> {
            Location loc = new Location();
            loc.setTenantId(tenantId);
            loc.setCode("STAGING");
            loc.setName("Receiving / Staging");
            loc.setType("ZONE");
            loc.setParentLocationId(mainId);
            loc.setActive(true);
            loc.setTimezone("UTC");
            return locationRepository.save(loc);
        });
    }

    private void backfillPositions(Long tenantId) {
        int count = 0;
        for (InventoryItem item : inventoryRepository.findByTenantId(tenantId)) {
            stockPositionService.ensurePositionFromItem(item);
            count++;
        }
        log.info("DataInitializer: ensured stock positions for {} items (tenant {})", count, tenantId);
    }

    private void ensureConfig(Long tenantId, Long defaultLocationId) {
        if (configRepository.findByTenantId(tenantId).isPresent()) return;
        TenantInventoryConfig config = new TenantInventoryConfig();
        config.setTenantId(tenantId);
        config.setProfileCode("GENERAL");
        config.setEnabledModules(
            "[\"RESERVATIONS\",\"LOT_TRACKING\",\"SERIAL_TRACKING\",\"TRANSFERS\",\"CYCLE_COUNTS\",\"ATTRIBUTES\"]");
        config.setDefaultLocationId(defaultLocationId);
        config.setAllowNegativeStock(false);
        config.setAutoReserveOnPoApproval(true);
        config.setAutoReceiveOnDelivery(true);
        config.setLowStockStrategy("MIN_MAX");
        config.setValuationMethod("AVERAGE");
        configRepository.save(config);
    }

    private void ensureReasonCodes(Long tenantId) {
        seedReason(tenantId, "DAMAGED", "Damaged goods", "ADJUSTMENT,ISSUE", false);
        seedReason(tenantId, "EXPIRED", "Expired stock", "ADJUSTMENT,ISSUE", false);
        seedReason(tenantId, "THEFT", "Theft / loss", "ADJUSTMENT", true);
        seedReason(tenantId, "SAMPLE", "Sample / demo", "ISSUE", false);
        seedReason(tenantId, "CORRECTION", "Manual correction", "ADJUSTMENT", false);
        seedReason(tenantId, "COUNT_VARIANCE", "Cycle count variance", "CYCLE_COUNT,ADJUSTMENT", false);
    }

    private void seedReason(Long tenantId, String code, String label, String types, boolean approval) {
        if (reasonCodeRepository.findByTenantIdAndCode(tenantId, code).isPresent()) return;
        ReasonCode rc = new ReasonCode();
        rc.setTenantId(tenantId);
        rc.setCode(code);
        rc.setLabel(label);
        rc.setMovementTypes(types);
        rc.setRequiresApproval(approval);
        rc.setActive(true);
        reasonCodeRepository.save(rc);
    }

    private void ensureAttributes(Long tenantId) {
        seedAttr(tenantId, "ITEM", "barcode", "Barcode", "STRING", false, 1);
        seedAttr(tenantId, "ITEM", "hazmatClass", "Hazmat Class", "STRING", false, 2);
    }

    private void seedAttr(Long tenantId, String entityType, String key, String label, String dataType,
                          boolean required, int sort) {
        if (attributeDefinitionRepository.findByTenantIdAndEntityTypeAndAttrKey(tenantId, entityType, key).isPresent()) {
            return;
        }
        AttributeDefinition def = new AttributeDefinition();
        def.setTenantId(tenantId);
        def.setEntityType(entityType);
        def.setAttrKey(key);
        def.setLabel(label);
        def.setDataType(dataType);
        def.setRequired(required);
        def.setSortOrder(sort);
        attributeDefinitionRepository.save(def);
    }

    private void seedInventoryItems(Long locationId) {
        save("IT-001", "Laptop - Dell XPS 15",
                "16GB RAM, 512GB SSD — replenishment via PO #4",
                2, 10, 60, "units", "Warehouse A - Shelf 1", "IT Equipment", locationId);
        save("IT-002", "Wireless Mouse", "Logitech MX Master 3", 45, 10, 80, "units", "Warehouse A - Shelf 2", "IT Equipment", locationId);
        save("IT-003", "USB-C Hub", "7-in-1 USB-C hub", 38, 10, 80, "units", "Warehouse A - Shelf 2", "IT Equipment", locationId);
        save("IT-004", "Monitor - 27 inch 4K", "LG 27UK850", 8, 5, 30, "units", "Warehouse A - Shelf 3", "IT Equipment", locationId);
        save("IT-005", "Mechanical Keyboard", "Cherry MX Blue", 22, 10, 60, "units", "Warehouse A - Shelf 3", "IT Equipment", locationId);
        save("OS-001", "A4 Paper Ream", "Restocked via PO #5", 810, 100, 1200, "reams", "Warehouse B - Shelf 1", "Office Supplies", locationId);
        save("OS-002", "Ballpoint Pens (Box)", "Replenishment in transit via PO #2", 6, 10, 100, "boxes", "Warehouse B - Shelf 1", "Office Supplies", locationId);
        save("OS-003", "Stapler", "Heavy-duty desktop stapler", 18, 5, 40, "units", "Warehouse B - Shelf 2", "Office Supplies", locationId);
        save("OS-004", "Sticky Notes Pack", "Critical — PO #2 in transit", 0, 10, 80, "packs", "Warehouse B - Shelf 2", "Office Supplies", locationId);
        save("OS-005", "File Folders (Box)", "Low — PO #2 in transit", 4, 10, 60, "boxes", "Warehouse B - Shelf 3", "Office Supplies", locationId);
        save("OS-006", "Whiteboard Markers Set", "Set of 8", 30, 10, 80, "sets", "Warehouse B - Shelf 3", "Office Supplies", locationId);
        save("FN-001", "Ergonomic Office Chair", "Pending PO #3", 3, 5, 40, "units", "Warehouse C - Bay 1", "Furniture", locationId);
        save("FN-002", "Standing Desk", "Critical — PO #3 pending", 0, 5, 30, "units", "Warehouse C - Bay 1", "Furniture", locationId);
        save("FN-003", "3-Drawer Pedestal", "Mobile pedestal", 20, 5, 40, "units", "Warehouse C - Bay 2", "Furniture", locationId);
        save("FN-004", "Bookshelf - 5 Tier", "180cm tall", 7, 3, 20, "units", "Warehouse C - Bay 2", "Furniture", locationId);
        save("FN-005", "Conference Table", "10-seat oval", 2, 2, 10, "units", "Warehouse C - Bay 3", "Furniture", locationId);
        save("CM-001", "Raised Floor Tile 600x600mm", "Consumed by PO #1", 0, 20, 200, "tiles", "Warehouse D - Bay 1", "Construction Materials", locationId);
        save("CM-002", "Cable Management Tray", "Consumed by PO #1", 0, 10, 100, "units", "Warehouse D - Bay 1", "Construction Materials", locationId);
        save("CM-003", "Portland Cement (Bag)", "50kg bag", 85, 30, 300, "bags", "Warehouse D - Bay 2", "Construction Materials", locationId);
        save("CM-004", "Plywood Sheet 18mm", "2440x1220mm", 40, 15, 100, "sheets", "Warehouse D - Bay 2", "Construction Materials", locationId);
        save("CM-005", "Paint - White Emulsion (20L)", "Interior emulsion", 22, 10, 60, "buckets", "Warehouse D - Bay 3", "Construction Materials", locationId);
        save("EL-001", "Network Switch 24-Port", "Cisco Catalyst 9200", 1, 3, 15, "units", "Warehouse E - Shelf 1", "Electronics", locationId);
        save("EL-002", "Wireless Access Point", "Cisco Meraki MR46", 2, 5, 20, "units", "Warehouse E - Shelf 1", "Electronics", locationId);
        save("EL-003", "Router - Enterprise", "Fortinet FortiGate 100F", 0, 2, 6, "units", "Warehouse E - Shelf 2", "Electronics", locationId);
        save("EL-004", "UPS 1500VA", "APC 1500VA", 9, 3, 20, "units", "Warehouse E - Shelf 2", "Electronics", locationId);
        save("EL-005", "HDMI Cable 2m", "HDMI 2.0", 75, 20, 150, "units", "Warehouse E - Shelf 3", "Electronics", locationId);
        save("EL-006", "CAT6 Cable (Box 305m)", "CAT6 UTP", 3, 5, 25, "boxes", "Warehouse E - Shelf 3", "Electronics", locationId);
        log.info("Seeded 26 inventory items at MAIN warehouse.");
    }

    private void save(String code, String name, String description, int qty, int min, int max,
                      String unit, String location, String category, Long locationId) {
        InventoryItem item = new InventoryItem();
        item.setTenantId(1L);
        item.setItemCode(code);
        item.setName(name);
        item.setDescription(description);
        item.setQuantity(qty);
        item.setReservedQuantity(0);
        item.setMinStock(min);
        item.setMaxStock(max);
        item.setUnit(unit);
        item.setLocation(location);
        item.setCategory(category);
        item.setLocationId(locationId);
        item.setItemType("STOCK");
        item.setTrackingMode("NONE");
        item.setBaseUom(unit);
        inventoryRepository.save(item);
    }

    private void ensureDemoUomAndKit(Long tenantId) {
        inventoryRepository.findByTenantIdAndItemCode(tenantId, "OS-001").ifPresent(paper -> {
            if (uomConversionRepository.findByTenantIdAndItemIdAndFromUomAndToUom(
                    tenantId, paper.getId(), "CASE", "REAMS").isEmpty()) {
                UomConversion conv = new UomConversion();
                conv.setTenantId(tenantId);
                conv.setItemId(paper.getId());
                conv.setFromUom("CASE");
                conv.setToUom("REAMS");
                conv.setFactor(new BigDecimal("10"));
                uomConversionRepository.save(conv);
                log.info("Seeded UOM conversion CASE→REAMS for OS-001");
            }
        });

        InventoryItem mouse = inventoryRepository.findByTenantIdAndItemCode(tenantId, "IT-002").orElse(null);
        InventoryItem hub = inventoryRepository.findByTenantIdAndItemCode(tenantId, "IT-003").orElse(null);
        if (mouse == null || hub == null) return;

        InventoryItem kit = inventoryRepository.findByTenantIdAndItemCode(tenantId, "KIT-DESK-01")
            .orElseGet(() -> {
                InventoryItem k = new InventoryItem();
                k.setTenantId(tenantId);
                k.setItemCode("KIT-DESK-01");
                k.setName("Desk Starter Kit");
                k.setDescription("Mouse + USB-C Hub kit");
                k.setQuantity(0);
                k.setReservedQuantity(0);
                k.setMinStock(2);
                k.setMaxStock(50);
                k.setUnit("kits");
                k.setBaseUom("kits");
                k.setCategory("IT Equipment");
                k.setItemType("KIT");
                k.setTrackingMode("NONE");
                k.setLocationId(mouse.getLocationId());
                k.setLocation(mouse.getLocation());
                return inventoryRepository.save(k);
            });

        if (kitComponentRepository.findByTenantIdAndKitItemId(tenantId, kit.getId()).isEmpty()) {
            KitComponent c1 = new KitComponent();
            c1.setTenantId(tenantId);
            c1.setKitItemId(kit.getId());
            c1.setKitItemCode(kit.getItemCode());
            c1.setComponentItemId(mouse.getId());
            c1.setComponentItemCode(mouse.getItemCode());
            c1.setQuantityPerKit(1);
            kitComponentRepository.save(c1);

            KitComponent c2 = new KitComponent();
            c2.setTenantId(tenantId);
            c2.setKitItemId(kit.getId());
            c2.setKitItemCode(kit.getItemCode());
            c2.setComponentItemId(hub.getId());
            c2.setComponentItemCode(hub.getItemCode());
            c2.setQuantityPerKit(1);
            kitComponentRepository.save(c2);
            log.info("Seeded BOM for KIT-DESK-01");
        }
    }
}
