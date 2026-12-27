package com.procurement.procurementservice.infrastructure.client;

import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

import java.util.Collections;
import java.util.List;
import java.util.Map;

@Slf4j
@Component
@RequiredArgsConstructor
public class InventoryClient {

    private final WebClient inventoryWebClient;

    @CircuitBreaker(name = "inventoryService", fallbackMethod = "listItemsFallback")
    @Retry(name = "inventoryService")
    public List<Map<String, Object>> listItems(int page, int size) {
        Map<String, Object> pageResp = OutboundAuthFilter.apply(
                inventoryWebClient.get()
                    .uri(uriBuilder -> uriBuilder
                        .path("/api/inventory")
                        .queryParam("page", page)
                        .queryParam("size", size)
                        .queryParam("sort", "name-asc")
                        .build())
            )
            .retrieve()
            .bodyToMono(new ParameterizedTypeReference<Map<String, Object>>() {})
            .doOnError(e -> log.error("Error listing inventory: {}", e.getMessage()))
            .block();
        if (pageResp == null) return List.of();
        Object content = pageResp.get("content");
        if (content instanceof List<?> list) {
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> items = (List<Map<String, Object>>) list;
            return items;
        }
        return List.of();
    }

    public List<Map<String, Object>> listItemsFallback(int page, int size, Throwable t) {
        log.warn("Inventory list fallback: {}", t.getMessage());
        return Collections.emptyList();
    }
}
