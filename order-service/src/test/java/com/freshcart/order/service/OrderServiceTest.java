package com.freshcart.order.service;

import com.freshcart.order.client.InventoryClient;
import com.freshcart.order.client.ProductClient;
import com.freshcart.order.dto.InventoryResponse;
import com.freshcart.order.dto.OrderItemRequest;
import com.freshcart.order.dto.OrderRequest;
import com.freshcart.order.dto.OrderResponse;
import com.freshcart.order.dto.ProductResponse;
import com.freshcart.order.entity.Order;
import com.freshcart.order.entity.OrderItem;
import com.freshcart.order.enums.OrderStatus;
import com.freshcart.order.enums.PaymentStatus;
import com.freshcart.order.exception.OrderNotFoundException;
import com.freshcart.order.repository.OrderItemRepository;
import com.freshcart.order.repository.OrderRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrderServiceTest {

    @Mock
    private OrderRepository orderRepository;
    @Mock
    private OrderItemRepository orderItemRepository;
    @Mock
    private InventoryClient inventoryClient;
    @Mock
    private ProductClient productClient;

    private OrderService orderService;

    @BeforeEach
    void setUp() {
        orderService = new OrderService(orderRepository, orderItemRepository, inventoryClient, productClient);
    }

    private ProductResponse product(Long id, String name, BigDecimal price) {
        ProductResponse product = new ProductResponse();
        product.setId(id);
        product.setName(name);
        product.setFinalPrice(price);
        product.setIsAvailable(true);
        return product;
    }

    private OrderItemRequest item(Long productId, int quantity) {
        OrderItemRequest item = new OrderItemRequest();
        item.setProductId(productId);
        item.setQuantity(quantity);
        return item;
    }

    private OrderRequest orderRequest() {
        OrderRequest request = new OrderRequest();
        request.setUserId(3L);
        request.setStoreId("VJA-01");
        request.setDeliveryAddress("Vijayawada");
        request.setItems(List.of(item(1L, 2)));
        return request;
    }

    private Order order(Long id) {
        Order order = new Order();
        order.setId(id);
        order.setUserId(3L);
        order.setStatus(OrderStatus.CREATED);
        order.setPaymentStatus(PaymentStatus.PENDING);
        order.setStoreId("VJA-01");
        order.setTotalAmount(new BigDecimal("100.00"));
        return order;
    }

    @Test
    void placeOrder_reservesStockAndConfirmsWithPendingPayment() {
        when(productClient.getProduct(1L)).thenReturn(product(1L, "Milk", new BigDecimal("50.00")));
        InventoryResponse inventory = new InventoryResponse();
        inventory.setAvailableQuantity(8);
        when(inventoryClient.reserveProduct(1L, 2, "VJA-01")).thenReturn(inventory);
        when(orderRepository.save(any(Order.class))).thenAnswer(invocation -> {
            Order order = invocation.getArgument(0);
            order.setId(1L);
            return order;
        });

        OrderResponse response = orderService.placeOrder(orderRequest());

        assertNotNull(response.getOrderId());
        assertEquals("CONFIRMED", response.getStatus());
        assertEquals("PENDING", response.getPaymentStatus());
        assertEquals(0, response.getTotalAmount().compareTo(new BigDecimal("100.00")));
        assertEquals(1, response.getItems().size());
    }

    @Test
    void placeOrder_failure_releasesReservedStock() {
        when(productClient.getProduct(1L)).thenReturn(product(1L, "Milk", new BigDecimal("50.00")));
        InventoryResponse inventory = new InventoryResponse();
        when(inventoryClient.reserveProduct(1L, 2, "VJA-01")).thenReturn(inventory);
        when(productClient.getProduct(2L)).thenThrow(new RuntimeException("product service down"));

        OrderRequest request = orderRequest();
        request.setItems(List.of(item(1L, 2), item(2L, 1)));

        assertThrows(RuntimeException.class, () -> orderService.placeOrder(request));

        verify(inventoryClient).releaseProduct(eq(1L), eq(2), eq("VJA-01"));
    }

    @Test
    void cancelOrder_marksCancelledAndReleasesStock() {
        Order order = order(5L);
        OrderItem orderItem = new OrderItem();
        orderItem.setProductId(1L);
        orderItem.setProductName("Milk");
        orderItem.setQuantity(2);
        orderItem.setSubtotal(new BigDecimal("100.00"));

        when(orderRepository.findById(5L)).thenReturn(Optional.of(order));
        when(orderItemRepository.findByOrderId(5L)).thenReturn(List.of(orderItem));
        when(orderRepository.save(any(Order.class))).thenAnswer(invocation -> invocation.getArgument(0));

        OrderResponse response = orderService.cancelOrder(5L);

        assertEquals("CANCELLED", response.getStatus());
        verify(inventoryClient).releaseProduct(1L, 2, "VJA-01");
    }

    @Test
    void markOrderPaid_completesPendingPayment() {
        Order order = order(5L);
        when(orderRepository.findById(5L)).thenReturn(Optional.of(order));
        when(orderRepository.save(any(Order.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(orderItemRepository.findByOrderId(5L)).thenReturn(List.of());

        OrderResponse response = orderService.markOrderPaid(5L);

        assertEquals("PAID", response.getPaymentStatus());
    }

    @Test
    void markOrderPaid_alreadyPaid_throws() {
        Order order = order(5L);
        order.setPaymentStatus(PaymentStatus.PAID);
        when(orderRepository.findById(5L)).thenReturn(Optional.of(order));

        assertThrows(IllegalStateException.class, () -> orderService.markOrderPaid(5L));
    }

    @Test
    void getOrderById_notFound_throws() {
        when(orderRepository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(OrderNotFoundException.class, () -> orderService.getOrderById(99L));
    }
}