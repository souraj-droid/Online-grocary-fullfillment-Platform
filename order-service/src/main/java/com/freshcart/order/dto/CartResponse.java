package com.freshcart.order.dto;

import java.math.BigDecimal;
import java.util.List;

public class CartResponse {

    private Long userId;
    private List<CartItemResponse> items;
    private int totalItems;
    private BigDecimal totalAmount;

    public CartResponse(Long userId, List<CartItemResponse> items, int totalItems, BigDecimal totalAmount) {
        this.userId = userId;
        this.items = items;
        this.totalItems = totalItems;
        this.totalAmount = totalAmount;
    }

    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }
    public List<CartItemResponse> getItems() { return items; }
    public void setItems(List<CartItemResponse> items) { this.items = items; }
    public int getTotalItems() { return totalItems; }
    public void setTotalItems(int totalItems) { this.totalItems = totalItems; }
    public BigDecimal getTotalAmount() { return totalAmount; }
    public void setTotalAmount(BigDecimal totalAmount) { this.totalAmount = totalAmount; }
}
