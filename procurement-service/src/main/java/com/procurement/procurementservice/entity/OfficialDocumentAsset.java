package com.procurement.procurementservice.entity;

import jakarta.persistence.*;
import lombok.Data;
import org.hibernate.annotations.Filter;
import java.time.LocalDateTime;

@Entity
@Table(name = "official_document_assets", uniqueConstraints = @UniqueConstraint(name = "uk_official_asset", columnNames = {"tenantId", "assetType", "assetKey", "version"}))
@Filter(name = "tenantFilter", condition = "tenant_id = :tenantId")
@Data
public class OfficialDocumentAsset {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(nullable = false) private Long tenantId;
    /** TEMPLATE or STAMP. */ @Column(nullable = false, length = 20) private String assetType;
    @Column(nullable = false, length = 80) private String assetKey;
    @Column(nullable = false, length = 120) private String name;
    private Integer version = 1;
    private boolean active = true;
    @Column(length = 16) private String language;
    @Column(columnDefinition = "TEXT") private String editableContent;
    private String contentType;
    @Column(columnDefinition = "BYTEA") private byte[] binaryContent;
    private LocalDateTime createdAt = LocalDateTime.now();
}
