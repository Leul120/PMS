package com.procurement.procurementservice.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Filter;

import java.math.BigDecimal;

@Entity
@Table(name = "RequisitionItem", indexes = {
    @Index(name = "idx_req_item_tenant_id", columnList = "tenantId")
})
@Filter(name = "tenantFilter", condition = "tenant_id = :tenantId")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class RequisitionItem {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long itemId;

    @Column(nullable = false)
    private Long tenantId;

    @ManyToOne
    @JoinColumn(name = "requisitionId")
    private PurchaseRequisition requisition;

    private String itemCode;

    private String itemName;
    
    private String description;
    
    private Integer quantity;

    /** Quantity already allocated to RFQs/RFIs via split sourcing. */
    private Integer allocatedQuantity = 0;
    
    private String unit;
    
    private BigDecimal estimatedUnitPrice;
    
    private String category; // IT, Construction, Stationery, etc.

    /** Optional link to inventory item master. */
    private Long inventoryItemId;
}
