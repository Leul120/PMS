package com.procurement.rfqbiddingservice.infrastructure.client;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "services")
public class ServiceProperties {
    private ServiceConfig auth;
    private ServiceConfig vendor;
    private ServiceConfig scoring;

    @Data
    public static class ServiceConfig {
        private String url;
    }
}
