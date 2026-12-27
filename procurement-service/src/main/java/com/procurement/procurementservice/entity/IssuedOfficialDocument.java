package com.procurement.procurementservice.entity;
import jakarta.persistence.*;
import lombok.Data;
import org.hibernate.annotations.Filter;
import java.time.LocalDateTime;
@Entity @Table(name="issued_official_documents", indexes=@Index(name="idx_issued_document_ref",columnList="tenantId, referenceNumber"))
@Filter(name="tenantFilter", condition="tenant_id = :tenantId") @Data
public class IssuedOfficialDocument {
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
 @Column(nullable=false) private Long tenantId;
 @Column(nullable=false,unique=true,length=100) private String referenceNumber;
 @Column(nullable=false) private Long templateId; private Long stampId;
 @Column(nullable=false,length=80) private String entityType; @Column(nullable=false) private Long entityId;
 @Column(nullable=false,length=64) private String sha256;
 @Column(columnDefinition="TEXT") private String signatorySummary;
 @Column(nullable=false,columnDefinition="BYTEA") private byte[] pdfContent;
 private Long issuedBy; private LocalDateTime issuedAt=LocalDateTime.now();
}
