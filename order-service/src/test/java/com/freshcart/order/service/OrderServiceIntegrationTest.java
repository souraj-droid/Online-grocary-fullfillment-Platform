package com.freshcart.order.service;

import com.freshcart.order.dto.InventoryResponse;
import com.freshcart.order.dto.OrderItemRequest;
import com.freshcart.order.dto.OrderRequest;
import com.freshcart.order.dto.OrderResponse;
import com.freshcart.order.dto.ProductResponse;
import com.freshcart.order.client.InventoryClient;
import com.freshcart.order.client.ProductClient;
import com.freshcart.order.entity.Order;
import com.freshcart.order.entity.OrderItem;
import com.freshcart.order.enums.OrderStatus;
import com.freshcart.order.enums.PaymentStatus;
import com.freshcart.order.repository.OrderItemRepository;
import com.freshcart.order.repository.OrderRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.doNothing;

@Testcontainers
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.NONE,
    properties = {
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.datasource.username=test",
        "spring.datasource.password=test"
    }
)
class OrderServiceIntegrationTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine")
        .withDatabaseName("orderdb")
        .withUsername("test")
        .withPassword("test");

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private OrderItemRepository orderItemRepository;

    @MockBean
    private InventoryClient inventoryClient;

    @MockBean
    private ProductClient productClient;

    @Autowired
    private OrderService orderService;

    @BeforeEach
    void setUp() {
        when(productClient.getProduct(1L)).thenReturn(product(1L, "Milk", new BigDecimal("50.00")));
        when(inventoryClient.reserveProduct(eq(1L), any(), any())).thenReturn(inventory(8));
        doNothing().when(inventoryClient).releaseProduct(eq(1L), any(), any());
        doNothing().when(inventoryClient).confirmReservation(eq(1L), any(), any());
    }

    @AfterEach
    void tearDown() {
        orderItemRepository.deleteAll();
        orderRepository.deleteAll();
    }

    @Test
    void placeOrder_fullSaga_reservesAndConfirmsStock() {
        OrderRequest request = new OrderRequest();
        request.setUserId(3L);
        request.setStoreId("VJA-01");
        request.setDeliveryAddress("Vijayawada");
        OrderItemRequest item1 = new OrderItemRequest();
        item1.setProductId(1L);
        item1.setQuantity(2);
        request.setItems(List.of(item1));

        OrderResponse response = orderService.placeOrder(request);

        assertThat(response.getOrderId()).isNotNull();
        assertThat(response.getStatus()).isEqualTo(OrderStatus.CONFIRMED.name());
        assertThat(response.getPaymentStatus()).isEqualTo(PaymentStatus.PENDING.name());
        assertThat(response.getTotalAmount()).isEqualByComparingTo("100.00");

        // Verify stock was reserved AND confirmed
        verify(inventoryClient).reserveProduct(eq(1L), eq(2), eq("VJA-01"));
        verify(inventoryClient).confirmReservation(eq(1L), eq(2), eq("VJA-01"));

        // Verify order persisted in DB
        assertThat(orderRepository.findById(response.getOrderId())).isPresent();
    }

    @Test
    void cancelOrder_releasesReservedStock() {
        OrderRequest request = new OrderRequest();
        request.setUserId(3L);
        request.setStoreId("VJA-01");
        request.setDeliveryAddress("Vijayawada");
        OrderItemRequest item1 = new OrderItemRequest();
        item1.setProductId(1L);
        item1.setQuantity(2);
        request.setItems(List.of(item1));

        OrderResponse placed = orderService.placeOrder(request);
        OrderResponse cancelled = orderService.cancelOrder(placed.getOrderId());

        assertThat(cancelled.getStatus()).isEqualTo(OrderStatus.CANCELLED.name());
        verify(inventoryClient).releaseProduct(eq(1L), eq(2), eq("VJA-01"));
    }

    private ProductResponse product(Long id, String name, BigDecimal price) {
        ProductResponse p = new ProductResponse();
        p.setId(id);
        p.setName(name);
        p.setFinalPrice(price);
        p.setIsAvailable(true);
        return p;
    }

    private InventoryResponse inventory(int available) {
        InventoryResponse inv = new InventoryResponse();
        inv.setAvailableQuantity(available);
        return inv;
    }
}
