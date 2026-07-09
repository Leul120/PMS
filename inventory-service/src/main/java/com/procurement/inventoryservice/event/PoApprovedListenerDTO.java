package com.procurement.inventoryservice.event;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Mirrors the shape of procurement-service's {@code POApprovedEvent} JSON payload
 * (published to the {@code po.approved} topic) so that it can be converted from
 * the raw {@code Map<String,Object>} the Kafka consumer receives.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class PoApprovedListenerDTO {
    private Long tenantId;
    private Long poId;
    private Long rfqId;
    private Long requisitionId;
    private Long vendorId;
    private List<PoApprovedLineListenerDTO> lines;
}
