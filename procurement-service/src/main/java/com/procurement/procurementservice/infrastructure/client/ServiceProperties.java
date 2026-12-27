package com.procurement.procurementservice.infrastructure.client;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "services")
public class ServiceProperties {
    private ServiceConfig rfq;
    private ServiceConfig vendor;
    private ServiceConfig inventory;

    @Data
    public static class ServiceConfig {
        private String url;
    }
}
