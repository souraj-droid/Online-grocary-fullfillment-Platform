package com.freshcart.order.client;

import com.freshcart.order.dto.InventoryResponse;
import com.freshcart.order.exception.InventoryCompensationException;
import com.freshcart.order.util.IdentityPropagator;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

@Component
public class InventoryClient {

    private static final Logger log = LoggerFactory.getLogger(InventoryClient.class);

    private final WebClient.Builder webClientBuilder;

    public InventoryClient(WebClient.Builder webClientBuilder) {
        this.webClientBuilder = webClientBuilder;
    }

    @CircuitBreaker(name = "inventoryService", fallbackMethod = "inventoryFallback")
    public InventoryResponse reserveProduct(Long productId, Integer quantity, String storeId) {
        Map<String, Object> request = new HashMap<>();
        request.put("productId", productId);
        request.put("quantity", quantity);
        request.put("storeId", storeId);

        return webClientBuilder.build()
                .post()
                .uri("http://INVENTORY-SERVICE/inventory/reserve")
                .headers(IdentityPropagator::propagate)
                .bodyValue(request)
                .retrieve()
                .bodyToMono(InventoryResponse.class)
                .block(Duration.ofSeconds(5));
    }

    @CircuitBreaker(name = "inventoryService", fallbackMethod = "releaseFallback")
    public void releaseProduct(Long productId, Integer quantity, String storeId) {
        Map<String, Object> request = new HashMap<>();
        request.put("productId", productId);
        request.put("quantity", quantity);
        request.put("storeId", storeId);

        webClientBuilder.build()
                .post()
                .uri("http://INVENTORY-SERVICE/inventory/release")
                .headers(IdentityPropagator::propagate)
                .bodyValue(request)
                .retrieve()
                .bodyToMono(InventoryResponse.class)
                .block(Duration.ofSeconds(5));
    }

    @CircuitBreaker(name = "inventoryService", fallbackMethod = "confirmFallback")
    public void confirmReservation(Long productId, Integer quantity, String storeId) {
        Map<String, Object> request = new HashMap<>();
        request.put("productId", productId);
        request.put("quantity", quantity);
        request.put("storeId", storeId);

        webClientBuilder.build()
                .post()
                .uri("http://INVENTORY-SERVICE/inventory/confirm")
                .headers(IdentityPropagator::propagate)
                .bodyValue(request)
                .retrieve()
                .bodyToMono(InventoryResponse.class)
                .block(Duration.ofSeconds(5));
    }

    public InventoryResponse inventoryFallback(Long productId, Integer quantity, String storeId, Throwable t) {
        log.warn("Inventory service unavailable. Product {}: {}", productId, t.getMessage());
        throw new com.freshcart.order.exception.InventoryUnavailableException(
                "Inventory service is currently unavailable. Please try again.");
    }

    public void releaseFallback(Long productId, Integer quantity, String storeId, Throwable t) {
        log.error("COMPENSATION RELEASE FAILED — product {} qty {} store {} — stock may be leaked. {}", 
                productId, quantity, storeId, t.getMessage());
        throw new InventoryCompensationException(
                "Compensation release failed for product " + productId + 
                ". Stock may be leaked. Manual intervention required.");
    }

    public void confirmFallback(Long productId, Integer quantity, String storeId, Throwable t) {
        log.error("RESERVATION CONFIRMATION FAILED — product {} qty {} store {} — stock stays reserved: {}", 
                productId, quantity, storeId, t.getMessage());
        // Non-fatal — order is confirmed; compensation can release on cancel
    }
}