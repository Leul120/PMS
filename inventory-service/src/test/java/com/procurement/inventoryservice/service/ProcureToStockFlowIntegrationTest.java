package com.procurement.inventoryservice.service;

import com.procurement.inventoryservice.domain.ReferenceType;
import com.procurement.inventoryservice.dto.PackLineConfirmRequest;
import com.procurement.inventoryservice.dto.PackShipRequest;
import com.procurement.inventoryservice.dto.WaveRequest;
import com.procurement.inventoryservice.entity.InventoryItem;
import com.procurement.inventoryservice.entity.Location;
import com.procurement.inventoryservice.entity.OutboxEvent;
import com.procurement.inventoryservice.entity.PackOrder;
import com.procurement.inventoryservice.entity.PickWave;
import com.procurement.inventoryservice.event.PoApprovedLineListenerDTO;
import com.procurement.inventoryservice.repository.InventoryRepository;
import com.procurement.inventoryservice.repository.OutboxEventRepository;
import com.procurement.inventoryservice.repository.StockPositionRepository;
import com.procurement.inventoryservice.tenant.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

@SpringBootTest
@ActiveProfiles("test")
@Import(ProcureToStockFlowIntegrationTest.KafkaTestConfig.class)
@Transactional
class ProcureToStockFlowIntegrationTest {

    private static final Long TENANT_ID = 1L;

    @Autowired PurchaseSupplyService purchaseSupplyService;
    @Autowired MovementService movementService;
    @Autowired WarehouseDepthService warehouseDepthService;
    @Autowired LocationService locationService;
    @Autowired InventoryConfigService configService;
    @Autowired StockPositionService stockPositionService;
    @Autowired InventoryService inventoryService;
    @Autowired InventoryRepository inventoryRepository;
    @Autowired StockPositionRepository positionRepository;
    @Autowired OutboxEventRepository outboxEventRepository;

    @TestConfiguration
    static class KafkaTestConfig {
        @Bean
        @Primary
        KafkaTemplate<String, Object> kafkaTemplate() {
            return mock(KafkaTemplate.class);
        }

        @Bean(name = "defaultRetryTopicKafkaTemplate")
        KafkaTemplate<String, Object> defaultRetryTopicKafkaTemplate() {
            return mock(KafkaTemplate.class);
        }
    }

    private Location warehouse;
    private InventoryItem item;

    @BeforeEach
    void seed() {
        TenantContext.setCurrentTenant(TENANT_ID);
        configService.getOrCreate(TENANT_ID);

        warehouse = locationService.ensureDefaultWarehouse(TENANT_ID);

        item = new InventoryItem();
        item.setTenantId(TENANT_ID);
        item.setItemCode("FLOW-001");
        item.setName("Flow Test Widget");
        item.setQuantity(0);
        item.setReservedQuantity(0);
        item.setMinStock(5);
        item.setMaxStock(100);
        item.setLocationId(warehouse.getId());
        item.setItemType("STOCK");
        item.setTrackingMode("NONE");
        item.setBaseUom("EA");
        item = inventoryRepository.save(item);
        stockPositionService.ensurePositionFromItem(item);

        movementService.receive(item, 10, null, "Seed stock", warehouse.getId(), 1L,
            ReferenceType.MANUAL.name(), null, null, null, BigDecimal.valueOf(50));
        item = inventoryRepository.findById(item.getId()).orElseThrow();
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    @Test
    void supplyReceiveWavePickPackShipFlow() {
        Long poId = 9001L;

        int onHandBeforeSupply = item.getQuantity();
        purchaseSupplyService.upsertFromPoApproved(TENANT_ID, poId, 44L, List.of(
            PoApprovedLineListenerDTO.builder()
                .itemCode("FLOW-001")
                .itemName("Flow Test Widget")
                .quantity(5)
                .unit("EA")
                .unitPrice(55)
                .build()
        ));
        item = inventoryRepository.findById(item.getId()).orElseThrow();
        assertEquals(onHandBeforeSupply, item.getQuantity());
        assertEquals(5, purchaseSupplyService.onOrderQty(TENANT_ID, "FLOW-001"));

        BigDecimal unitCost = purchaseSupplyService.applyDeliveryReceipt(
            TENANT_ID, poId, "FLOW-001", 5, warehouse.getId());
        assertNotNull(unitCost);
        movementService.receive(item, 5, null, "PO receipt", warehouse.getId(), 1L,
            ReferenceType.DELIVERY.name(), poId, null, null, unitCost);
        item = inventoryRepository.findById(item.getId()).orElseThrow();
        assertEquals(15, item.getQuantity());
        assertEquals(0, purchaseSupplyService.onOrderQty(TENANT_ID, "FLOW-001"));

        int onHandBeforePick = item.getQuantity();

        WaveRequest waveReq = new WaveRequest();
        waveReq.setFromLocationId(warehouse.getId());
        waveReq.setNotes("Integration test wave");
        WaveRequest.WaveLineRequest line = new WaveRequest.WaveLineRequest();
        line.setItemCode("FLOW-001");
        line.setQuantity(3);
        line.setLocationId(warehouse.getId());
        waveReq.setLines(List.of(line));

        PickWave wave = warehouseDepthService.createWave(waveReq, 1L);
        assertEquals("OPEN", wave.getStatus());

        PickWave executed = warehouseDepthService.executeWave(wave.getId(), 1L);
        assertEquals("COMPLETED", executed.getStatus());

        item = inventoryRepository.findById(item.getId()).orElseThrow();
        assertEquals(onHandBeforePick - 3, item.getQuantity());

        PackOrder pack = warehouseDepthService.createPackFromWave(wave.getId(), 1L);
        PackLineConfirmRequest confirm = new PackLineConfirmRequest();
        confirm.setItemCode("FLOW-001");
        confirm.setQuantity(3);
        warehouseDepthService.confirmPackLine(pack.getId(), confirm);
        assertEquals("PACKED", warehouseDepthService.listPacks().get(0).getStatus());

        PackShipRequest shipReq = new PackShipRequest();
        shipReq.setCarrierCode("TEST");
        shipReq.setTrackingNumber("TRK-INT-001");
        PackOrder shipped = warehouseDepthService.shipPack(pack.getId(), shipReq, 1L);
        assertEquals("SHIPPED", shipped.getStatus());

        item = inventoryRepository.findById(item.getId()).orElseThrow();
        assertEquals(onHandBeforePick - 3, item.getQuantity());
    }

    @Test
    void scheduledLowStockCheckEnqueuesOutboxWithoutReadOnlyFailure() {
        item.setQuantity(2);
        item.setMinStock(10);
        item.setReservedQuantity(0);
        inventoryRepository.save(item);
        positionRepository.findByTenantIdAndItemIdAndLocationId(TENANT_ID, item.getId(), warehouse.getId())
            .ifPresent(pos -> {
                pos.setOnHand(2);
                pos.setReserved(0);
                if (pos.getVersion() == null) pos.setVersion(0L);
                positionRepository.save(pos);
            });
        stockPositionService.syncItemRollup(item);

        long before = outboxEventRepository.count();
        inventoryService.scheduledLowStockCheck();
        long after = outboxEventRepository.count();

        assertTrue(after > before, "low-stock scheduler should enqueue outbox rows");
        List<OutboxEvent> pending = outboxEventRepository.findByStatusOrderByCreatedAtDesc("PENDING");
        assertTrue(pending.stream().anyMatch(e -> "inventory.low-stock".equals(e.getTopic())
            && TENANT_ID.equals(e.getTenantId())));
    }
}
