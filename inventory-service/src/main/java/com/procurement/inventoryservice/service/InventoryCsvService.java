package com.procurement.inventoryservice.service;

import com.procurement.inventoryservice.dto.CsvImportResult;
import com.procurement.inventoryservice.entity.InventoryItem;
import com.procurement.inventoryservice.entity.Location;
import com.procurement.inventoryservice.exception.InventoryException;
import com.procurement.inventoryservice.repository.InventoryRepository;
import com.procurement.inventoryservice.repository.LocationRepository;
import com.procurement.inventoryservice.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Catalog CSV export / import (upsert by itemCode).
 * Quantity is applied only when creating a new item.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class InventoryCsvService {

    public static final String[] HEADERS = {
        "itemCode", "barcode", "name", "description", "quantity", "minStock", "maxStock",
        "reorderPoint", "reorderQuantity",
        "unit", "category", "locationCode", "itemType", "trackingMode", "baseUom"
    };

    private final InventoryRepository inventoryRepository;
    private final LocationRepository locationRepository;
    private final StockPositionService stockPositionService;

    @Transactional(readOnly = true)
    public String exportCsv() {
        Long tenantId = TenantContext.requireCurrentTenant();
        List<InventoryItem> items = inventoryRepository.findByTenantId(tenantId);
        Map<Long, String> locationCodes = new HashMap<>();
        for (Location loc : locationRepository.findByTenantId(tenantId)) {
            locationCodes.put(loc.getId(), loc.getCode());
        }

        StringWriter out = new StringWriter();
        out.write(String.join(",", HEADERS));
        out.write("\n");
        for (InventoryItem item : items) {
            String locCode = item.getLocationId() != null
                ? locationCodes.getOrDefault(item.getLocationId(), "")
                : "";
            out.write(escape(item.getItemCode()));
            out.write(",");
            out.write(escape(nullToEmpty(item.getBarcode())));
            out.write(",");
            out.write(escape(nullToEmpty(item.getName())));
            out.write(",");
            out.write(escape(nullToEmpty(item.getDescription())));
            out.write(",");
            out.write(String.valueOf(item.getQuantity() != null ? item.getQuantity() : 0));
            out.write(",");
            out.write(String.valueOf(item.getMinStock() != null ? item.getMinStock() : 0));
            out.write(",");
            out.write(String.valueOf(item.getMaxStock() != null ? item.getMaxStock() : 1));
            out.write(",");
            out.write(item.getReorderPoint() != null ? String.valueOf(item.getReorderPoint()) : "");
            out.write(",");
            out.write(item.getReorderQuantity() != null ? String.valueOf(item.getReorderQuantity()) : "");
            out.write(",");
            out.write(escape(nullToEmpty(item.getUnit())));
            out.write(",");
            out.write(escape(nullToEmpty(item.getCategory())));
            out.write(",");
            out.write(escape(nullToEmpty(locCode)));
            out.write(",");
            out.write(escape(nullToEmpty(item.getItemType())));
            out.write(",");
            out.write(escape(nullToEmpty(item.getTrackingMode())));
            out.write(",");
            out.write(escape(nullToEmpty(item.getBaseUom())));
            out.write("\n");
        }
        return out.toString();
    }

    public String templateCsv() {
        return String.join(",", HEADERS) + "\n"
            + "INV-SAMPLE,,Sample Item,Optional description,10,5,100,5,20,pcs,General,MAIN,STOCK,NONE,pcs\n";
    }

    @Transactional
    public CsvImportResult importCsv(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new InventoryException("CSV file is required");
        }
        String name = file.getOriginalFilename() != null ? file.getOriginalFilename().toLowerCase(Locale.ROOT) : "";
        if (!name.endsWith(".csv") && !name.isBlank()) {
            throw new InventoryException("File must be a .csv");
        }

        Long tenantId = TenantContext.requireCurrentTenant();
        Map<String, Long> locationByCode = new HashMap<>();
        for (Location loc : locationRepository.findByTenantId(tenantId)) {
            if (loc.getCode() != null) {
                locationByCode.put(loc.getCode().trim().toUpperCase(Locale.ROOT), loc.getId());
            }
        }

        int created = 0;
        int updated = 0;
        int skipped = 0;
        List<String> errors = new ArrayList<>();

        try (BufferedReader reader = new BufferedReader(
            new InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8))) {

            String headerLine = reader.readLine();
            if (headerLine == null || headerLine.isBlank()) {
                throw new InventoryException("CSV is empty");
            }
            if (headerLine.startsWith("\uFEFF")) {
                headerLine = headerLine.substring(1);
            }
            Map<String, Integer> col = mapHeader(parseLine(headerLine));
            if (!col.containsKey("itemcode") || !col.containsKey("name")) {
                throw new InventoryException("CSV must include itemCode and name columns");
            }

            String line;
            int row = 1;
            while ((line = reader.readLine()) != null) {
                row++;
                if (line.isBlank()) continue;
                List<String> cells = parseLine(line);
                try {
                    String itemCode = cell(cells, col, "itemcode").trim();
                    String itemName = cell(cells, col, "name").trim();
                    if (itemCode.isEmpty() || itemName.isEmpty()) {
                        skipped++;
                        errors.add("Row " + row + ": itemCode and name are required");
                        continue;
                    }

                    String barcode = optional(cells, col, "barcode");
                    String description = optional(cells, col, "description");
                    Integer quantity = parseIntOr(optional(cells, col, "quantity"), 0);
                    Integer minStock = parseIntOr(optional(cells, col, "minstock"), 0);
                    Integer maxStock = parseIntOr(optional(cells, col, "maxstock"), Math.max(minStock, 1));
                    if (maxStock < 1) maxStock = 1;
                    if (maxStock < minStock) maxStock = minStock;
                    Integer reorderPoint = optionalInt(cells, col, "reorderpoint");
                    Integer reorderQuantity = optionalInt(cells, col, "reorderquantity");
                    String unit = optional(cells, col, "unit");
                    String category = optional(cells, col, "category");
                    String locationCode = optional(cells, col, "locationcode");
                    String itemType = optional(cells, col, "itemtype");
                    String trackingMode = optional(cells, col, "trackingmode");
                    String baseUom = optional(cells, col, "baseuom");

                    Long locationId = null;
                    String locationName = null;
                    if (locationCode != null && !locationCode.isBlank()) {
                        locationId = locationByCode.get(locationCode.trim().toUpperCase(Locale.ROOT));
                        if (locationId == null) {
                            errors.add("Row " + row + ": unknown locationCode " + locationCode);
                        } else {
                            locationName = locationRepository.findById(locationId).map(Location::getName).orElse(null);
                        }
                    }

                    String normalizedBarcode = normalizeBarcode(barcode);
                    if (normalizedBarcode != null) {
                        Optional<InventoryItem> byBarcode = inventoryRepository
                            .findByTenantIdAndBarcode(tenantId, normalizedBarcode);
                        if (byBarcode.isPresent() && !byBarcode.get().getItemCode().equalsIgnoreCase(itemCode)) {
                            skipped++;
                            errors.add("Row " + row + ": barcode already used by " + byBarcode.get().getItemCode());
                            continue;
                        }
                    }

                    Optional<InventoryItem> existing = inventoryRepository
                        .findByTenantIdAndItemCode(tenantId, itemCode);
                    if (existing.isPresent()) {
                        InventoryItem item = existing.get();
                        item.setName(itemName);
                        item.setDescription(emptyToNull(description));
                        item.setMinStock(minStock);
                        item.setMaxStock(maxStock);
                        if (reorderPoint != null) item.setReorderPoint(reorderPoint);
                        if (reorderQuantity != null) item.setReorderQuantity(reorderQuantity);
                        if (unit != null && !unit.isBlank()) item.setUnit(unit.trim());
                        if (category != null) item.setCategory(emptyToNull(category));
                        if (locationId != null) {
                            item.setLocationId(locationId);
                            item.setLocation(locationName);
                        }
                        if (itemType != null && !itemType.isBlank()) item.setItemType(itemType.trim().toUpperCase(Locale.ROOT));
                        if (trackingMode != null && !trackingMode.isBlank()) {
                            item.setTrackingMode(trackingMode.trim().toUpperCase(Locale.ROOT));
                        }
                        if (baseUom != null && !baseUom.isBlank()) item.setBaseUom(baseUom.trim());
                        else if (unit != null && !unit.isBlank()) item.setBaseUom(unit.trim());
                        if (barcode != null) item.setBarcode(normalizedBarcode);
                        inventoryRepository.save(item);
                        updated++;
                    } else {
                        InventoryItem item = new InventoryItem();
                        item.setTenantId(tenantId);
                        item.setItemCode(itemCode);
                        item.setBarcode(normalizedBarcode);
                        item.setName(itemName);
                        item.setDescription(emptyToNull(description));
                        item.setQuantity(Math.max(0, quantity != null ? quantity : 0));
                        item.setReservedQuantity(0);
                        item.setMinStock(minStock);
                        item.setMaxStock(maxStock);
                        item.setReorderPoint(reorderPoint);
                        item.setReorderQuantity(reorderQuantity);
                        item.setUnit(emptyToNull(unit));
                        item.setCategory(emptyToNull(category));
                        item.setLocationId(locationId);
                        item.setLocation(locationName);
                        item.setItemType(itemType != null && !itemType.isBlank()
                            ? itemType.trim().toUpperCase(Locale.ROOT) : "STOCK");
                        item.setTrackingMode(trackingMode != null && !trackingMode.isBlank()
                            ? trackingMode.trim().toUpperCase(Locale.ROOT) : "NONE");
                        item.setBaseUom(baseUom != null && !baseUom.isBlank()
                            ? baseUom.trim()
                            : (unit != null && !unit.isBlank() ? unit.trim() : null));
                        item = inventoryRepository.save(item);
                        stockPositionService.ensurePositionFromItem(item);
                        created++;
                    }
                } catch (Exception ex) {
                    skipped++;
                    errors.add("Row " + row + ": " + ex.getMessage());
                    log.warn("CSV import row {} failed: {}", row, ex.getMessage());
                }
            }
        } catch (IOException e) {
            throw new InventoryException("Failed to read CSV: " + e.getMessage());
        }

        if (errors.size() > 50) {
            errors = new ArrayList<>(errors.subList(0, 50));
            errors.add("… additional errors truncated");
        }

        return CsvImportResult.builder()
            .created(created)
            .updated(updated)
            .skipped(skipped)
            .errors(errors)
            .build();
    }

    private Map<String, Integer> mapHeader(List<String> headers) {
        Map<String, Integer> map = new HashMap<>();
        for (int i = 0; i < headers.size(); i++) {
            String key = headers.get(i).trim().toLowerCase(Locale.ROOT).replace("_", "");
            if (!key.isEmpty()) map.put(key, i);
        }
        return map;
    }

    private String cell(List<String> cells, Map<String, Integer> col, String key) {
        Integer idx = col.get(key);
        if (idx == null || idx >= cells.size()) return "";
        return cells.get(idx) != null ? cells.get(idx) : "";
    }

    private String optional(List<String> cells, Map<String, Integer> col, String key) {
        if (!col.containsKey(key)) return null;
        return cell(cells, col, key);
    }

    private Integer parseIntOr(String raw, int defaultVal) {
        if (raw == null || raw.isBlank()) return defaultVal;
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException e) {
            throw new InventoryException("invalid number: " + raw);
        }
    }

    private Integer optionalInt(List<String> cells, Map<String, Integer> col, String key) {
        if (!col.containsKey(key)) return null;
        String raw = cell(cells, col, key);
        if (raw == null || raw.isBlank()) return null;
        return parseIntOr(raw, 0);
    }

    private String normalizeBarcode(String barcode) {
        if (barcode == null) return null;
        String trimmed = barcode.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private String emptyToNull(String s) {
        if (s == null) return null;
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }

    private String nullToEmpty(String s) {
        return s == null ? "" : s;
    }

    private String escape(String value) {
        if (value == null) return "";
        boolean needsQuotes = value.contains(",") || value.contains("\"") || value.contains("\n") || value.contains("\r");
        String escaped = value.replace("\"", "\"\"");
        return needsQuotes ? "\"" + escaped + "\"" : escaped;
    }

    /** Minimal RFC4180-style CSV line parser. */
    static List<String> parseLine(String line) {
        List<String> result = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < line.length() && line.charAt(i + 1) == '"') {
                        cur.append('"');
                        i++;
                    } else {
                        inQuotes = false;
                    }
                } else {
                    cur.append(c);
                }
            } else {
                if (c == '"') {
                    inQuotes = true;
                } else if (c == ',') {
                    result.add(cur.toString());
                    cur.setLength(0);
                } else {
                    cur.append(c);
                }
            }
        }
        result.add(cur.toString());
        return result;
    }
}
