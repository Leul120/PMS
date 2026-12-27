package com.procurement.rfqbiddingservice.repository;

import com.procurement.rfqbiddingservice.entity.BidRound;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface BidRoundRepository extends JpaRepository<BidRound, Long> {
    List<BidRound> findByRfqIdOrderByRoundNumberAsc(Long rfqId);

    Optional<BidRound> findFirstByRfqIdAndStatusOrderByRoundNumberDesc(Long rfqId, String status);

    Optional<BidRound> findFirstByRfqIdOrderByRoundNumberDesc(Long rfqId);

    @Modifying
    @Query("UPDATE BidRound r SET r.status = 'CLOSED' WHERE r.rfqId = :rfqId AND r.status = 'OPEN'")
    int closeOpenRounds(@Param("rfqId") Long rfqId);
}
