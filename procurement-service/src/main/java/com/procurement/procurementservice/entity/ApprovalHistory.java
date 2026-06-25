package com.procurement.procurementservice.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Filter;

import java.time.LocalDateTime;

@Entity
@Table(name = "ApprovalHistory", indexes = {
    @Index(name = "idx_approval_tenant_id", columnList = "tenantId"),
    @Index(name = "idx_approval_po_id", columnList = "purchase_order_id")
})
@Filter(name = "tenantFilter", condition = "tenant_id = :tenantId")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ApprovalHistory {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long approvalId;

    @Column(nullable = false)
    private Long tenantId;

    @ManyToOne
    @JoinColumn(name = "requisitionId")
    private PurchaseRequisition requisition;

    @ManyToOne
    @JoinColumn(name = "purchase_order_id")
    private PurchaseOrder purchaseOrder;

    private Long approverId;

    private String approverRole;

    private Integer approvalLevel;

    private String decision; // APPROVED, REJECTED

    private String comments;

    private LocalDateTime approvedAt;
}
