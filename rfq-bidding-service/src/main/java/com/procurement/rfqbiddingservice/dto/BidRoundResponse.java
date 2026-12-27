package com.procurement.rfqbiddingservice.dto;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Builder
public class BidRoundResponse {
    private Long roundId;
    private Long rfqId;
    private Integer roundNumber;
    private LocalDateTime opensAt;
    private LocalDateTime closesAt;
    private String status;
}
