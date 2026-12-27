package com.procurement.rfqbiddingservice.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class OpenAuctionRoundRequest {
    /** New round deadline; defaults to RFQ deadline or now+7d. */
    private LocalDateTime closesAt;

    /**
     * When set, updates RFQ.sealedBidding for the new round
     * (e.g. false to run an open reverse auction after a sealed round 1).
     */
    private Boolean sealedBidding;
}
