package com.procurement.inventoryservice.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LocationResponse {
    private Long id;
    private Long tenantId;
    private String code;
    private String name;
    private String type;
    private Long parentLocationId;
    private Integer pickSequence;
    private String aisle;
    private String bay;
    private String address;
    private String timezone;
    private boolean active;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
