package com.procurement.procurementservice.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Filter;

import java.time.LocalDateTime;

@Entity
@Table(name = "contract_amendments", indexes = {
    @Index(name = "idx_contract_amend_contract", columnList = "contractId"),
    @Index(name = "idx_contract_amend_tenant", columnList = "tenantId")
})
@Filter(name = "tenantFilter", condition = "tenant_id = :tenantId")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ContractAmendment {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long tenantId;

    @Column(nullable = false)
    private Long contractId;

    /** Business amendment version after this change (matches Contract.amendmentVersion). */
    @Column(nullable = false)
    private Integer amendmentVersion;

    @Column(nullable = false, length = 500)
    private String reason;

    @Column(columnDefinition = "TEXT")
    private String snapshotJson;

    private Long amendedBy;

    private LocalDateTime amendedAt = LocalDateTime.now();
}
