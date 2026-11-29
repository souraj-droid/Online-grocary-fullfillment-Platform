package com.freshcart.order.controller;

import com.freshcart.order.dto.OrderRequest;
import com.freshcart.order.dto.OrderResponse;
import com.freshcart.order.service.OrderService;
import com.freshcart.order.util.IdentityUtil;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/orders")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @PostMapping
    public ResponseEntity<OrderResponse> placeOrder(
            @Valid @RequestBody OrderRequest request,
            @RequestHeader(value = "X-User-Id", required = false) String xUserId,
            @RequestHeader(value = "X-User-Role", required = false) String xUserRole) {
        Long userId = IdentityUtil.resolve(xUserId);
        if (userId == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        // A CUSTOMER can only place orders for themselves; ADMIN can place for any user
        if (!"ADMIN".equals(xUserRole) && request.getUserId() != null && !request.getUserId().equals(userId)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        request.setUserId(userId);
        return ResponseEntity.status(HttpStatus.CREATED).body(orderService.placeOrder(request));
    }

    @GetMapping
    public ResponseEntity<List<OrderResponse>> getAllOrders(
            @RequestHeader(value = "X-User-Role", required = false) String xUserRole) {
        if (!"ADMIN".equals(xUserRole)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        return ResponseEntity.ok(orderService.getAllOrders());
    }

    @GetMapping("/{orderId}")
    public ResponseEntity<OrderResponse> getOrderById(@PathVariable Long orderId,
            @RequestHeader(value = "X-User-Id", required = false) String xUserId,
            @RequestHeader(value = "X-User-Role", required = false) String xUserRole) {
        OrderResponse order = orderService.getOrderById(orderId);
        // CUSTOMER can only view their own orders; ADMIN/STORE_MANAGER can view any
        if (!"ADMIN".equals(xUserRole) && !"STORE_MANAGER".equals(xUserRole)) {
            Long uid = IdentityUtil.resolve(xUserId);
            if (uid == null || !uid.equals(order.getUserId())) {
                return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
            }
        }
        return ResponseEntity.ok(order);
    }

    @GetMapping("/user/{userId}")
    public ResponseEntity<List<OrderResponse>> getOrdersByUser(
            @PathVariable Long userId,
            @RequestHeader(value = "X-User-Id", required = false) String xUserId,
            @RequestHeader(value = "X-User-Role", required = false) String xUserRole) {
        Long resolved = IdentityUtil.resolve(xUserId);
        // CUSTOMER can only view their own orders
        if (!"ADMIN".equals(xUserRole) && !"STORE_MANAGER".equals(xUserRole)) {
            if (resolved == null || !resolved.equals(userId)) {
                return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
            }
        }
        return ResponseEntity.ok(orderService.getOrdersByUser(resolved != null ? resolved : userId));
    }

    @PutMapping("/{orderId}/pay")
    public ResponseEntity<OrderResponse> pay(@PathVariable Long orderId,
            @RequestHeader(value = "X-User-Id", required = false) String xUserId,
            @RequestHeader(value = "X-User-Role", required = false) String xUserRole) {
        OrderResponse order = orderService.getOrderById(orderId);
        // Only the order owner or ADMIN can pay
        if (!"ADMIN".equals(xUserRole)) {
            Long uid = IdentityUtil.resolve(xUserId);
            if (uid == null || !uid.equals(order.getUserId())) {
                return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
            }
        }
        return ResponseEntity.ok(orderService.markOrderPaid(orderId));
    }

    @PutMapping("/{orderId}/status")
    public ResponseEntity<OrderResponse> updateStatus(@PathVariable Long orderId,
                                                      @RequestParam String status,
            @RequestHeader(value = "X-User-Role", required = false) String xUserRole) {
        if (!"ADMIN".equals(xUserRole)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        return ResponseEntity.ok(orderService.updateOrderStatus(orderId, status));
    }

    @PutMapping("/{orderId}/cancel")
    public ResponseEntity<OrderResponse> cancelOrder(@PathVariable Long orderId,
            @RequestHeader(value = "X-User-Id", required = false) String xUserId,
            @RequestHeader(value = "X-User-Role", required = false) String xUserRole) {
        OrderResponse order = orderService.getOrderById(orderId);
        // Only the order owner or ADMIN can cancel
        if (!"ADMIN".equals(xUserRole)) {
            Long uid = IdentityUtil.resolve(xUserId);
            if (uid == null || !uid.equals(order.getUserId())) {
                return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
            }
        }
        return ResponseEntity.ok(orderService.cancelOrder(orderId));
    }

    @GetMapping("/{orderId}/tracking")
    public ResponseEntity<Map<String, Object>> trackOrder(@PathVariable Long orderId,
            @RequestHeader(value = "X-User-Id", required = false) String xUserId,
            @RequestHeader(value = "X-User-Role", required = false) String xUserRole) {
        OrderResponse order = orderService.getOrderById(orderId);
        // Only the order owner or ADMIN/STORE_MANAGER can track
        if (!"ADMIN".equals(xUserRole) && !"STORE_MANAGER".equals(xUserRole)) {
            Long uid = IdentityUtil.resolve(xUserId);
            if (uid == null || !uid.equals(order.getUserId())) {
                return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
            }
        }
        Map<String, Object> tracking = new HashMap<>();
        tracking.put("orderId", order.getOrderId());
        tracking.put("currentStatus", order.getStatus());
        tracking.put("estimatedDelivery", "Today by 20:15");
        return ResponseEntity.ok(tracking);
    }
}