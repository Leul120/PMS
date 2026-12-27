package com.procurement.procurementservice.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI procurementOpenAPI() {
        return new OpenAPI()
            .components(new Components())
            .info(new Info()
                .title("Procurement Service API")
                .description("""
                    Create endpoints honor optional header Idempotency-Key (max 128 chars) on:
                    POST /api/procurement/requisitions, POST /api/purchase-orders,
                    POST /api/procurement/contracts. Replay responses include Idempotency-Replayed: true.
                    Soft-delete for POs: POST /api/purchase-orders/{id}/cancel (status Cancelled).
                    """)
                .version("1.0"));
    }
}
