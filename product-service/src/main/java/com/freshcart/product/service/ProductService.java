package com.freshcart.product.service;

import com.freshcart.product.dto.ProductRequest;
import com.freshcart.product.dto.ProductResponse;
import com.freshcart.product.entity.Product;
import com.freshcart.product.exception.ProductNotFoundException;
import com.freshcart.product.repository.ProductRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Service
public class ProductService {

    private static final Logger log = LoggerFactory.getLogger(ProductService.class);

    private final ProductRepository productRepository;

    public ProductService(ProductRepository productRepository) {
        this.productRepository = productRepository;
    }

    public ProductResponse createProduct(ProductRequest request) {
        Product product = new Product();
        applyRequest(product, request);
        product.setIsAvailable(request.getIsAvailable() == null ? true : request.getIsAvailable());
        Product saved = productRepository.save(product);
        log.info("Product created: {} with price {}", saved.getName(), saved.getFinalPrice());
        return mapToResponse(saved);
    }

    public List<ProductResponse> getAllProducts(int page, int size) {
        Pageable pageable = PageRequest.of(page, size);
        Page<Product> products = productRepository.findAll(pageable);
        return products.getContent().stream().map(this::mapToResponse).toList();
    }

    public ProductResponse getProductById(Long id) {
        Product product = findProduct(id);
        return mapToResponse(product);
    }

    public List<ProductResponse> getProductsByCategory(String category) {
        return productRepository.findByCategoryIgnoreCase(category)
                .stream().map(this::mapToResponse).toList();
    }

    public List<ProductResponse> searchProducts(String name) {
        return productRepository.searchByName(name)
                .stream().map(this::mapToResponse).toList();
    }

    public List<ProductResponse> getAvailableProducts() {
        return productRepository.findByIsAvailableTrue()
                .stream().map(this::mapToResponse).toList();
    }

    public List<ProductResponse> getProductsUnderPrice(BigDecimal maxPrice) {
        return productRepository.findByMaxPrice(maxPrice)
                .stream().map(this::mapToResponse).toList();
    }

    public ProductResponse updateProduct(Long id, ProductRequest request) {
        Product product = findProduct(id);
        applyRequest(product, request);
        Product updated = productRepository.save(product);
        log.info("Product updated: {}", updated.getName());
        return mapToResponse(updated);
    }

    public void deleteProduct(Long id) {
        Product product = findProduct(id);
        productRepository.delete(product);
        log.info("Product deleted: {}", product.getName());
    }

    public List<ProductResponse> getExpiringSoon(int days) {
        LocalDate cutoff = LocalDate.now().plusDays(days);
        return productRepository.findExpiringBefore(cutoff)
                .stream().map(this::mapToResponse).toList();
    }

    private Product findProduct(Long id) {
        return productRepository.findById(id)
                .orElseThrow(() -> new ProductNotFoundException("Product with ID " + id + " was not found"));
    }

    private void applyRequest(Product product, ProductRequest request) {
        product.setName(request.getName());
        product.setDescription(request.getDescription());
        product.setCategory(request.getCategory());
        product.setBrand(request.getBrand());
        product.setPrice(request.getPrice());
        product.setDiscount(request.getDiscount() == null ? BigDecimal.ZERO : request.getDiscount());
        product.setQuantity(request.getQuantity());
        product.setUnit(request.getUnit());
        product.setExpiryDate(request.getExpiryDate());
        product.setImageUrl(request.getImageUrl());
        if (request.getIsAvailable() != null) {
            product.setIsAvailable(request.getIsAvailable());
        }
    }

    private ProductResponse mapToResponse(Product product) {
        return new ProductResponse(
                product.getId(),
                product.getName(),
                product.getDescription(),
                product.getCategory(),
                product.getBrand(),
                product.getPrice(),
                product.getDiscount(),
                product.getFinalPrice(),
                product.getQuantity(),
                product.getUnit(),
                product.getExpiryDate(),
                product.getImageUrl(),
                product.getIsAvailable(),
                product.getCreatedAt(),
                product.getUpdatedAt()
        );
    }
}
