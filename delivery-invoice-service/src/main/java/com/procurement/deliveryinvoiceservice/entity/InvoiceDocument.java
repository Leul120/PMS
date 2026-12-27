package com.procurement.deliveryinvoiceservice.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;
import lombok.Data;
import org.hibernate.annotations.Filter;

import java.time.LocalDateTime;

@Entity
@Table(name = "invoice_document", indexes = {
    @Index(name = "idx_invoice_document_invoice", columnList = "tenantId, invoiceId"),
    @Index(name = "idx_invoice_document_checksum", columnList = "tenantId, invoiceId, checksumSha256")
})
@Filter(name = "tenantFilter", condition = "tenant_id = :tenantId")
@Data
public class InvoiceDocument {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long documentId;

    @Column(nullable = false)
    private Long tenantId;

    @Column(nullable = false)
    private Long invoiceId;

    @Column(nullable = false, length = 40)
    private String documentType;

    @Column(nullable = false, length = 255)
    private String filename;

    @Column(nullable = false, length = 100)
    private String contentType;

    @Column(nullable = false)
    private Long sizeBytes;

    @Column(nullable = false, length = 64)
    private String checksumSha256;

    @Lob
    @Column(nullable = false)
    private byte[] content;

    private Long uploadedBy;

    @Column(nullable = false)
    private LocalDateTime uploadedAt;
}
