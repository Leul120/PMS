package com.procurement.inventoryservice.event;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Mirrors the shape of delivery-invoice-service's {@code DeliveryCompletedEvent}
 * JSON payload (published to the {@code delivery.completed} topic) so that it can
 * be converted from the raw {@code Map<String,Object>} the Kafka consumer receives.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class DeliveryCompletedListenerDTO {
    private Long tenantId;
    private Long deliveryId;
    private Long poId;
    private Long vendorId;
    private List<DeliveryCompletedLineListenerDTO> lines;
}
