package com.freshcart.order.service;

import com.freshcart.order.client.ProductClient;
import com.freshcart.order.dto.CartItemRequest;
import com.freshcart.order.dto.CartItemResponse;
import com.freshcart.order.dto.CartResponse;
import com.freshcart.order.dto.ProductResponse;
import com.freshcart.order.entity.CartItem;
import com.freshcart.order.exception.CartItemNotFoundException;
import com.freshcart.order.repository.CartItemRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

@Service
public class CartService {

    private static final Logger log = LoggerFactory.getLogger(CartService.class);

    private final CartItemRepository cartItemRepository;
    private final ProductClient productClient;

    public CartService(CartItemRepository cartItemRepository, ProductClient productClient) {
        this.cartItemRepository = cartItemRepository;
        this.productClient = productClient;
    }

    @Transactional
    public CartResponse addToCart(CartItemRequest request) {
        ProductResponse product = productClient.getProduct(request.getProductId());
        if (product.getIsAvailable() == null || !product.getIsAvailable()) {
            throw new CartItemNotFoundException("Product is not available");
        }

        CartItem cartItem = cartItemRepository
                .findByUserIdAndProductId(request.getUserId(), request.getProductId())
                .orElseGet(() -> {
                    CartItem item = new CartItem();
                    item.setUserId(request.getUserId());
                    item.setProductId(request.getProductId());
                    item.setProductName(product.getName());
                    item.setPrice(product.getFinalPrice());
                    item.setQuantity(0);
                    return item;
                });

        cartItem.setQuantity(cartItem.getQuantity() + request.getQuantity());
        cartItem.setSubtotal(cartItem.getPrice().multiply(BigDecimal.valueOf(cartItem.getQuantity())));
        cartItemRepository.save(cartItem);

        log.info("Added {} of product {} to cart of user {}",
                request.getQuantity(), request.getProductId(), request.getUserId());
        return getCart(request.getUserId());
    }

    public CartResponse getCart(Long userId) {
        List<CartItem> items = cartItemRepository.findByUserId(userId);
        List<CartItemResponse> itemResponses = items.stream().map(item ->
                new CartItemResponse(
                        item.getProductId(),
                        item.getProductName(),
                        item.getQuantity(),
                        item.getPrice(),
                        item.getSubtotal()
                )).toList();

        int totalItems = items.stream().mapToInt(CartItem::getQuantity).sum();
        BigDecimal totalAmount = items.stream()
                .map(CartItem::getSubtotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        return new CartResponse(userId, itemResponses, totalItems, totalAmount);
    }

    @Transactional
    public CartResponse updateCartItem(CartItemRequest request) {
        CartItem cartItem = cartItemRepository
                .findByUserIdAndProductId(request.getUserId(), request.getProductId())
                .orElseThrow(() -> new CartItemNotFoundException(
                        "Product " + request.getProductId() + " not in cart"));

        cartItem.setQuantity(request.getQuantity());
        cartItem.setSubtotal(cartItem.getPrice().multiply(BigDecimal.valueOf(request.getQuantity())));
        cartItemRepository.save(cartItem);
        return getCart(request.getUserId());
    }

    @Transactional
    public CartResponse removeFromCart(Long userId, Long productId) {
        cartItemRepository.deleteByUserIdAndProductId(userId, productId);
        return getCart(userId);
    }

    @Transactional
    public void clearCart(Long userId) {
        cartItemRepository.deleteByUserId(userId);
        log.info("Cart cleared for user {}", userId);
    }
}
