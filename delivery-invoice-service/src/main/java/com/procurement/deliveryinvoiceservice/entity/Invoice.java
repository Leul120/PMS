package com.procurement.deliveryinvoiceservice.entity;

import jakarta.persistence.*;
import com.fasterxml.jackson.annotation.JsonManagedReference;
import lombok.Data;
import org.hibernate.annotations.Filter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "invoice", uniqueConstraints = {
    @UniqueConstraint(name = "uk_invoice_tenant_vendor_number", columnNames = {"tenantId", "vendorId", "vendorInvoiceNumber"})
}, indexes = {
    @Index(name = "idx_invoice_tenant_id", columnList = "tenantId"),
    @Index(name = "idx_invoice_tenant_po", columnList = "tenantId, poId"),
    @Index(name = "idx_invoice_po_id", columnList = "poId"),
    @Index(name = "idx_invoice_vendor_id", columnList = "vendorId"),
    @Index(name = "idx_invoice_status", columnList = "status"),
    @Index(name = "idx_invoice_discrepancy", columnList = "discrepancyFlag"),
    @Index(name = "idx_invoice_due_date", columnList = "dueDate"),
    @Index(name = "idx_invoice_approval_queue", columnList = "status, approvalDueAt")
})
@Filter(name = "tenantFilter", condition = "tenant_id = :tenantId")
@Data
public class Invoice {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long invoiceId;

    /** Prevents two simultaneous payment/match updates from silently overwriting each other. */
    @Version
    private Long version;

    @Column(nullable = false)
    private Long tenantId;

    private Long poId;
    private Long vendorId;
    private BigDecimal invoiceAmount;
    private String status;
    private LocalDate invoiceDate;
    private LocalDate accountingDate;
    private Long submittedBy;
    private String department;
    private String costCenter;
    private String category;
    private String vendorRisk;
    private Boolean discrepancyFlag;
    private String discrepancyReason;

    /** Supplier's own invoice number. */
    private String vendorInvoiceNumber;

    private LocalDate dueDate;

    @Column(length = 8)
    private String currency;

    @Column(length = 1000)
    private String description;

    /** Finance approver responsible for this invoice; null means unassigned queue. */
    private Long assignedApproverId;
    private String requiredApproverRole;

    /** SLA deadline for approval after a clean match. */
    private LocalDate approvalDueAt;

    /** Set once when the approval SLA is breached, preventing repeat escalation noise. */
    private LocalDateTime approvalEscalatedAt;

    /** Cumulative amount recorded via InvoicePayment rows. */
    @Column(nullable = false)
    private BigDecimal amountPaid = BigDecimal.ZERO;

    private BigDecimal adjustmentBalance = BigDecimal.ZERO;
    private Boolean paymentHold = false;
    private String paymentHoldReason;
    private Integer fraudRiskScore = 0;
    @Column(length = 1000)
    private String fraudFlags;
    private Boolean fraudReviewRequired = false;

    /**
     * The supplier's billed lines. Keeping these lines is essential for an
     * auditable PO → receipt → invoice match; a header total alone is not.
     */
    @OneToMany(mappedBy = "invoice", cascade = CascadeType.ALL, orphanRemoval = true)
    @JsonManagedReference
    private List<InvoiceLine> lines = new ArrayList<>();

    @Transient
    public BigDecimal getOpenBalance() {
        BigDecimal total = invoiceAmount != null ? invoiceAmount : BigDecimal.ZERO;
        BigDecimal paid = amountPaid != null ? amountPaid : BigDecimal.ZERO;
        BigDecimal adjustments = adjustmentBalance != null ? adjustmentBalance : BigDecimal.ZERO;
        BigDecimal open = total.add(adjustments).subtract(paid);
        return open.signum() < 0 ? BigDecimal.ZERO : open;
    }
}
