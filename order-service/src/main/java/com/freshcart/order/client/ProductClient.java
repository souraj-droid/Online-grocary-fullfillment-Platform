package com.freshcart.order.client;

import com.freshcart.order.dto.ProductResponse;
import com.freshcart.order.util.IdentityPropagator;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

import java.time.Duration;

@Component
public class ProductClient {

    private static final Logger log = LoggerFactory.getLogger(ProductClient.class);

    private final WebClient.Builder webClientBuilder;

    public ProductClient(WebClient.Builder webClientBuilder) {
        this.webClientBuilder = webClientBuilder;
    }

    @CircuitBreaker(name = "productService", fallbackMethod = "productFallback")
    public ProductResponse getProduct(Long productId) {
        return webClientBuilder.build()
                .get()
                .uri("http://PRODUCT-SERVICE/products/" + productId)
                .headers(IdentityPropagator::propagate)
                .retrieve()
                .bodyToMono(ProductResponse.class)
                .block(Duration.ofSeconds(5));
    }

    public ProductResponse productFallback(Long productId, Throwable t) {
        log.warn("Product service unavailable for product {}: {}", productId, t.getMessage());
        throw new com.freshcart.order.exception.ProductUnavailableException(
                "Product service is currently unavailable. Please try again.");
    }
}