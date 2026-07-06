package com.procurement.inventoryservice.dto;

import lombok.Builder;
import lombok.Data;

import java.util.List;

@Data
@Builder
public class PutawaySuggestionResponse {
    private Long itemId;
    private String itemCode;
    private Long suggestedLocationId;
    private String suggestedLocationCode;
    private String suggestedLocationName;
    private String strategy;
    private List<Candidate> candidates;

    @Data
    @Builder
    public static class Candidate {
        private Long locationId;
        private String code;
        private String name;
        private Integer onHand;
    }
}
