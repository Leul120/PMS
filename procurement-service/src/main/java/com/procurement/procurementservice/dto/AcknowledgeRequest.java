package com.procurement.procurementservice.dto;

import lombok.Data;

/** Optional fallback body when the caller's vendor cannot be resolved via VendorClient. */
@Data
public class AcknowledgeRequest {
    private Long vendorId;
}
