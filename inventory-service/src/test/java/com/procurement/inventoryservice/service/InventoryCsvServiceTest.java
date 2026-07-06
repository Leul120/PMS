package com.procurement.inventoryservice.service;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class InventoryCsvServiceTest {

    @Test
    void parseLineHandlesQuotedCommasAndEscapes() {
        List<String> cells = InventoryCsvService.parseLine("A,\"B, C\",\"D \"\"E\"\"\"");
        assertEquals(List.of("A", "B, C", "D \"E\""), cells);
    }

    @Test
    void parseLineHandlesSimpleRow() {
        List<String> cells = InventoryCsvService.parseLine("INV-1,,Widget,desc,10,5,100");
        assertEquals("INV-1", cells.get(0));
        assertEquals("", cells.get(1));
        assertEquals("Widget", cells.get(2));
        assertEquals("10", cells.get(4));
    }
}
