package com.freshcart.order.service;

import com.freshcart.order.client.InventoryClient;
import com.freshcart.order.client.ProductClient;
import com.freshcart.order.dto.*;
import com.freshcart.order.entity.Order;
import com.freshcart.order.entity.OrderItem;
import com.freshcart.order.enums.OrderStatus;
import com.freshcart.order.enums.PaymentStatus;
import com.freshcart.order.exception.OrderNotFoundException;
import com.freshcart.order.repository.OrderItemRepository;
import com.freshcart.order.repository.OrderRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Service
public class OrderService {

    private static final Logger log = LoggerFactory.getLogger(OrderService.class);

    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final InventoryClient inventoryClient;
    private final ProductClient productClient;

    public OrderService(OrderRepository orderRepository,
                        OrderItemRepository orderItemRepository,
                        InventoryClient inventoryClient,
                        ProductClient productClient) {
        this.orderRepository = orderRepository;
        this.orderItemRepository = orderItemRepository;
        this.inventoryClient = inventoryClient;
        this.productClient = productClient;
    }

    /**
     * Saga / compensating-transaction flow:
     * reserve inventory -> create order -> confirm.
     * If any step fails, previously reserved stock is released so the system
     * never leaks reservations (distributed consistency).
     */
    @Transactional
    public OrderResponse placeOrder(OrderRequest request) {
        log.info("Placing order for user {}", request.getUserId());

        List<OrderItemRequest> items = request.getItems();
        BigDecimal total = BigDecimal.ZERO;
        List<OrderItem> orderItems = new ArrayList<>();
        List<Long> reservedProductIds = new ArrayList<>();
        List<Integer> reservedQuantities = new ArrayList<>();

        try {
            for (OrderItemRequest item : items) {
                ProductResponse product = productClient.getProduct(item.getProductId());

                InventoryResponse inventory = inventoryClient.reserveProduct(
                        item.getProductId(), item.getQuantity(), request.getStoreId());
                log.info("Reserved {} units of product {} (available now: {})",
                        item.getQuantity(), item.getProductId(), inventory.getAvailableQuantity());
                reservedProductIds.add(item.getProductId());
                reservedQuantities.add(item.getQuantity());

                OrderItem orderItem = new OrderItem();
                orderItem.setProductId(item.getProductId());
                orderItem.setProductName(product.getName());
                orderItem.setQuantity(item.getQuantity());
                orderItem.setPrice(product.getFinalPrice());
                orderItem.setSubtotal(product.getFinalPrice().multiply(BigDecimal.valueOf(item.getQuantity())));

                total = total.add(orderItem.getSubtotal());
                orderItems.add(orderItem);
            }

            Order order = new Order();
            order.setUserId(request.getUserId());
            order.setTotalAmount(total);
            order.setStatus(OrderStatus.CREATED);
            order.setPaymentStatus(PaymentStatus.PENDING);
            order.setDeliveryAddress(request.getDeliveryAddress());
            order.setStoreId(request.getStoreId());

            Order savedOrder = orderRepository.save(order);

            for (OrderItem orderItem : orderItems) {
                orderItem.setOrder(savedOrder);
                orderItemRepository.save(orderItem);
            }
            order.setStatus(OrderStatus.CONFIRMED);
            orderRepository.save(order);

            // Saga step 3: confirm reservation — move stock from reserved to consumed
            try {
                for (int i = 0; i < items.size(); i++) {
                    inventoryClient.confirmReservation(
                            items.get(i).getProductId(),
                            items.get(i).getQuantity(),
                            request.getStoreId());
                }
                log.info("Order {}: reservations confirmed — stock consumed", savedOrder.getId());
            } catch (Exception e) {
                log.warn("Order {}: confirmation of reservations failed (stock stays reserved): {}", savedOrder.getId(), e.getMessage());
                // Non-fatal — order is confirmed; compensation can release on cancel
            }

            log.info("Order {} created and confirmed for user {}", savedOrder.getId(), request.getUserId());
            return buildOrderResponse(savedOrder, orderItems);
        } catch (Exception e) {
            log.error("Order placement failed for user {}; releasing reserved stock (compensation)", request.getUserId(), e);
            for (int i = 0; i < reservedProductIds.size(); i++) {
                try {
                    inventoryClient.releaseProduct(
                            reservedProductIds.get(i), reservedQuantities.get(i), request.getStoreId());
                } catch (Exception ex) {
                    log.warn("Compensation release failed for product {}: {}",
                            reservedProductIds.get(i), ex.getMessage());
                }
            }
            throw e;
        }
    }

    public OrderResponse getOrderById(Long orderId) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new OrderNotFoundException("Order with ID " + orderId + " was not found"));
        List<OrderItem> items = orderItemRepository.findByOrderId(orderId);
        return buildOrderResponse(order, items);
    }

    public List<OrderResponse> getOrdersByUser(Long userId) {
        List<Order> orders = orderRepository.findByUserId(userId);
        return orders.stream().map(order -> {
            List<OrderItem> items = orderItemRepository.findByOrderId(order.getId());
            return buildOrderResponse(order, items);
        }).toList();
    }

    public List<OrderResponse> getAllOrders() {
        List<Order> orders = orderRepository.findAll();
        return orders.stream().map(order -> {
            List<OrderItem> items = orderItemRepository.findByOrderId(order.getId());
            return buildOrderResponse(order, items);
        }).toList();
    }

    @Transactional
    public OrderResponse updateOrderStatus(Long orderId, String newStatus) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new OrderNotFoundException("Order with ID " + orderId + " was not found"));
        order.setStatus(OrderStatus.valueOf(newStatus.toUpperCase()));
        Order updated = orderRepository.save(order);
        List<OrderItem> items = orderItemRepository.findByOrderId(orderId);
        log.info("Order {} status updated to {}", orderId, newStatus);
        return buildOrderResponse(updated, items);
    }

    /**
     * Simulates the payment gateway confirming the order: PENDING -> PAID.
     */
    @Transactional
    public OrderResponse markOrderPaid(Long orderId) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new OrderNotFoundException("Order with ID " + orderId + " was not found"));
        if (order.getPaymentStatus() != PaymentStatus.PENDING) {
            throw new IllegalStateException("Payment can only be completed for orders in PENDING state");
        }
        order.setPaymentStatus(PaymentStatus.PAID);
        Order updated = orderRepository.save(order);
        List<OrderItem> items = orderItemRepository.findByOrderId(orderId);
        log.info("Order {} marked as PAID", orderId);
        return buildOrderResponse(updated, items);
    }

    /**
     * Cancellation also compensates: reserved stock is released back to inventory.
     */
    @Transactional
    public OrderResponse cancelOrder(Long orderId) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new OrderNotFoundException("Order with ID " + orderId + " was not found"));
        if (order.getStatus() == OrderStatus.DELIVERED) {
            throw new IllegalStateException("Cannot cancel a delivered order");
        }

        List<OrderItem> items = orderItemRepository.findByOrderId(orderId);
        for (OrderItem item : items) {
            try {
                inventoryClient.releaseProduct(item.getProductId(), item.getQuantity(), order.getStoreId());
            } catch (Exception ex) {
                log.warn("Release on cancel failed for product {}: {}", item.getProductId(), ex.getMessage());
            }
        }

        order.setStatus(OrderStatus.CANCELLED);
        Order updated = orderRepository.save(order);
        log.info("Order {} cancelled and stock released", orderId);
        return buildOrderResponse(updated, items);
    }

    private OrderResponse buildOrderResponse(Order order, List<OrderItem> items) {
        List<OrderItemResponse> itemResponses = items.stream().map(item ->
                new OrderItemResponse(
                        item.getProductId(),
                        item.getProductName(),
                        item.getQuantity(),
                        item.getPrice(),
                        item.getSubtotal()
                )).toList();

        return new OrderResponse(
                order.getId(),
                order.getUserId(),
                order.getOrderDate(),
                order.getTotalAmount(),
                order.getStatus().name(),
                order.getPaymentStatus().name(),
                order.getDeliveryAddress(),
                order.getStoreId(),
                itemResponses
        );
    }
}