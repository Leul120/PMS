package com.procurement.procurementservice.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Filter;
import org.hibernate.annotations.FilterDef;
import org.hibernate.annotations.ParamDef;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "PurchaseOrder", indexes = {
    @Index(name = "idx_po_tenant_id", columnList = "tenantId"),
    @Index(name = "idx_po_tenant_status", columnList = "tenantId, status"),
    @Index(name = "idx_po_status", columnList = "status"),
    @Index(name = "idx_po_vendor_id", columnList = "vendorId"),
    @Index(name = "idx_po_created_by", columnList = "createdBy")
})
@FilterDef(name = "tenantFilter", parameters = @ParamDef(name = "tenantId", type = Long.class))
@Filter(name = "tenantFilter", condition = "tenant_id = :tenantId")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PurchaseOrder {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long poId;

    @Column(nullable = false)
    private Long tenantId;

    private Long rfqId;

    private Long requisitionId;

    private Long bidId;

    /** When set, PO was released against a commercial contract (not RFQ-sourced). */
    private Long contractId;

    private Long vendorId;

    private BigDecimal totalAmount;

    private Long managerId;

    private String status;

    private LocalDate issueDate;

    private LocalDate expectedDeliveryDate;

    private Long approvedBy;

    private LocalDate approvalDate;

    /** Current step in a SEQUENTIAL approval workflow (1-based). Unused for TIER mode. */
    private Integer currentApprovalLevel = 1;

    /** When the PO entered Pending Approval (SLA clock). */
    private LocalDateTime pendingSince;

    private Long createdBy;

    private String department;

    private String costCenter;

    private String glAccount;

    @Column(length = 8)
    private String currency = "USD";

    private LocalDate acknowledgedAt;

    private Long acknowledgedBy;

    @Version
    private Long version;

    @OneToMany(mappedBy = "po", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<PurchaseOrderLine> lines = new ArrayList<>();
}
