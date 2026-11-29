package com.freshcart.product.service;

import com.freshcart.product.dto.ProductRequest;
import com.freshcart.product.dto.ProductResponse;
import com.freshcart.product.entity.Product;
import com.freshcart.product.exception.ProductNotFoundException;
import com.freshcart.product.repository.ProductRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProductServiceTest {

    @Mock
    private ProductRepository productRepository;

    private ProductService productService;

    @BeforeEach
    void setUp() {
        productService = new ProductService(productRepository);
    }

    private Product sampleProduct(Long id) {
        Product product = new Product();
        product.setId(id);
        product.setName("Milk");
        product.setCategory("Dairy");
        product.setPrice(new BigDecimal("50.00"));
        product.setDiscount(BigDecimal.ZERO);
        product.setFinalPrice(new BigDecimal("50.00"));
        product.setIsAvailable(true);
        return product;
    }

    @Test
    void createProduct_defaultsToAvailable() {
        ProductRequest request = new ProductRequest();
        request.setName("Milk");
        request.setCategory("Dairy");
        request.setPrice(new BigDecimal("50.00"));

        when(productRepository.save(any(Product.class))).thenAnswer(invocation -> {
            Product product = invocation.getArgument(0);
            product.setId(10L);
            return product;
        });

        ProductResponse response = productService.createProduct(request);

        assertNotNull(response.getId());
        assertEquals("Milk", response.getName());
        assertEquals(Boolean.TRUE, response.getIsAvailable());
    }

    @Test
    void updateProduct_overwritesFieldsAndSaves() {
        Product existing = sampleProduct(1L);
        when(productRepository.findById(1L)).thenReturn(Optional.of(existing));
        when(productRepository.save(any(Product.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ProductRequest request = new ProductRequest();
        request.setName("Milk 1L");
        request.setCategory("Dairy");
        request.setPrice(new BigDecimal("55.00"));

        ProductResponse response = productService.updateProduct(1L, request);

        assertEquals("Milk 1L", existing.getName());
        assertEquals("Milk 1L", response.getName());
    }

    @Test
    void getProductById_notFound_throws() {
        when(productRepository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(ProductNotFoundException.class, () -> productService.getProductById(99L));
    }

    @Test
    void getAllProducts_returnsPageContent() {
        when(productRepository.findAll(any(PageRequest.class)))
                .thenReturn(new PageImpl<>(List.of(sampleProduct(1L), sampleProduct(2L))));

        List<ProductResponse> result = productService.getAllProducts(0, 20);

        assertEquals(2, result.size());
    }

    @Test
    void searchProducts_mapsResults() {
        Product product = sampleProduct(1L);
        product.setName("Milk Ananda");
        when(productRepository.searchByName("milk")).thenReturn(List.of(product));

        List<ProductResponse> result = productService.searchProducts("milk");

        assertEquals(1, result.size());
        assertEquals("Milk Ananda", result.get(0).getName());
    }

    @Test
    void getProductsUnderPrice_filtersByMaxPrice() {
        when(productRepository.findByMaxPrice(new BigDecimal("100")))
                .thenReturn(List.of(sampleProduct(1L)));

        List<ProductResponse> result = productService.getProductsUnderPrice(new BigDecimal("100"));

        assertEquals(1, result.size());
    }

    @Test
    void deleteProduct_removesFoundProduct() {
        when(productRepository.findById(1L)).thenReturn(Optional.of(sampleProduct(1L)));

        productService.deleteProduct(1L);

        verify(productRepository).delete(any(Product.class));
    }

    @Test
    void finalPrice_usesComputedDiscountedValue() {
        Product product = sampleProduct(1L);
        product.setPrice(new BigDecimal("100.00"));
        product.setDiscount(new BigDecimal("10"));
        product.setFinalPrice(new BigDecimal("90.00"));
        when(productRepository.findById(1L)).thenReturn(Optional.of(product));

        ProductResponse response = productService.getProductById(1L);

        assertTrue(response.getFinalPrice().compareTo(new BigDecimal("90.00")) == 0);
    }
}