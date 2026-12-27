package com.procurement.rfqbiddingservice.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Filter;

import java.time.LocalDateTime;

@Entity
@Table(name = "bid_rounds", indexes = {
    @Index(name = "idx_bid_round_tenant", columnList = "tenantId"),
    @Index(name = "idx_bid_round_rfq", columnList = "tenantId, rfqId"),
    @Index(name = "idx_bid_round_status", columnList = "rfqId, status")
})
@Filter(name = "tenantFilter", condition = "tenant_id = :tenantId")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class BidRound {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long roundId;

    @Column(nullable = false)
    private Long tenantId;

    @Column(nullable = false)
    private Long rfqId;

    @Column(nullable = false)
    private Integer roundNumber = 1;

    @Column(nullable = false)
    private LocalDateTime opensAt;

    @Column(nullable = false)
    private LocalDateTime closesAt;

    /** OPEN | CLOSED */
    @Column(nullable = false, length = 20)
    private String status = "OPEN";
}
