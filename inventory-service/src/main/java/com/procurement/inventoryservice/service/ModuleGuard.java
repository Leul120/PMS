package com.procurement.inventoryservice.service;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
@RequiredArgsConstructor
public class ModuleGuard {

    public static final String RESERVATIONS = "RESERVATIONS";
    public static final String LOT_TRACKING = "LOT_TRACKING";
    public static final String SERIAL_TRACKING = "SERIAL_TRACKING";
    public static final String TRANSFERS = "TRANSFERS";
    public static final String CYCLE_COUNTS = "CYCLE_COUNTS";
    public static final String ATTRIBUTES = "ATTRIBUTES";
    public static final String KITS = "KITS";
    public static final String WAREHOUSE = "WAREHOUSE";
    public static final String RETURNS = "RETURNS";
    public static final String REPORTS = "REPORTS";

    private final InventoryConfigService configService;

    public void require(String moduleKey) {
        if (!configService.isModuleEnabled(moduleKey)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                "Inventory module disabled for this tenant: " + moduleKey);
        }
    }
}
