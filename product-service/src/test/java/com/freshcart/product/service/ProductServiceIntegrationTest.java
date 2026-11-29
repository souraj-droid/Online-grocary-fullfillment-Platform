package com.freshcart.product.service;

import com.freshcart.product.dto.ProductRequest;
import com.freshcart.product.dto.ProductResponse;
import com.freshcart.product.entity.Product;
import com.freshcart.product.exception.ProductNotFoundException;
import com.freshcart.product.repository.ProductRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Testcontainers
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.NONE,
    properties = {
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.datasource.username=test",
        "spring.datasource.password=test"
    }
)
class ProductServiceIntegrationTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine")
        .withDatabaseName("productdb")
        .withUsername("test")
        .withPassword("test");

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private ProductService productService;

    @BeforeEach
    void setUp() {
        productRepository.deleteAll();
    }

    @AfterEach
    void tearDown() {
        productRepository.deleteAll();
    }

    @Test
    void createProduct_persistsWithCorrectFinalPrice() {
        ProductRequest request = new ProductRequest();
        request.setName("Fresh Milk");
        request.setDescription("1 litre full cream milk");
        request.setCategory("Dairy");
        request.setBrand("Heritage");
        request.setPrice(new BigDecimal("65.00"));
        request.setDiscount(new BigDecimal("5"));
        request.setQuantity(120);
        request.setUnit("1L");
        request.setExpiryDate(LocalDate.now().plusDays(3));
        request.setIsAvailable(true);

        ProductResponse response = productService.createProduct(request);

        assertThat(response.getId()).isNotNull();
        assertThat(response.getName()).isEqualTo("Fresh Milk");
        assertThat(response.getFinalPrice()).isEqualByComparingTo("61.75");
        assertThat(response.getIsAvailable()).isTrue();
    }

    @Test
    void getProductById_notFound_throws() {
        assertThatThrownBy(() -> productService.getProductById(999L))
            .isInstanceOf(ProductNotFoundException.class);
    }

    @Test
    void searchProducts_returnsMatching() {
        ProductRequest milk = new ProductRequest();
        milk.setName("Fresh Milk");
        milk.setCategory("Dairy");
        milk.setPrice(new BigDecimal("65.00"));
        milk.setQuantity(120);
        productService.createProduct(milk);

        ProductRequest bread = new ProductRequest();
        bread.setName("Brown Bread");
        bread.setCategory("Bakery");
        bread.setPrice(new BigDecimal("45.00"));
        bread.setQuantity(200);
        productService.createProduct(bread);

        List<ProductResponse> results = productService.searchProducts("milk");

        assertThat(results).hasSize(1);
        assertThat(results.get(0).getName()).isEqualTo("Fresh Milk");
    }

    @Test
    void getProductsUnderPrice_filtersCorrectly() {
        ProductRequest cheap = new ProductRequest();
        cheap.setName("Bread");
        cheap.setPrice(new BigDecimal("45.00"));
        cheap.setQuantity(200);
        productService.createProduct(cheap);

        ProductRequest expensive = new ProductRequest();
        expensive.setName("Rice");
        expensive.setPrice(new BigDecimal("650.00"));
        expensive.setQuantity(80);
        productService.createProduct(expensive);

        List<ProductResponse> results = productService.getProductsUnderPrice(new BigDecimal("100.00"));

        assertThat(results).hasSize(1);
        assertThat(results.get(0).getName()).isEqualTo("Bread");
    }

    @Test
    void getAvailableProducts_filtersUnavailable() {
        ProductRequest available = new ProductRequest();
        available.setName("Milk");
        available.setPrice(new BigDecimal("65.00"));
        available.setQuantity(120);
        available.setIsAvailable(true);
        productService.createProduct(available);

        ProductRequest unavailable = new ProductRequest();
        unavailable.setName("Bread");
        unavailable.setPrice(new BigDecimal("45.00"));
        unavailable.setQuantity(0);
        unavailable.setIsAvailable(false);
        productService.createProduct(unavailable);

        List<ProductResponse> results = productService.getAvailableProducts();

        assertThat(results).hasSize(1);
        assertThat(results.get(0).getName()).isEqualTo("Milk");
    }

    @Test
    void updateProduct_changesPriceAndFinalPrice() {
        ProductRequest request = new ProductRequest();
        request.setName("Milk");
        request.setPrice(new BigDecimal("65.00"));
        request.setDiscount(new BigDecimal("5"));
        request.setQuantity(120);
        ProductResponse created = productService.createProduct(request);

        ProductRequest update = new ProductRequest();
        update.setName("Milk");
        update.setPrice(new BigDecimal("80.00"));
        update.setDiscount(new BigDecimal("10"));
        update.setQuantity(100);
        update.setIsAvailable(true);

        ProductResponse updated = productService.updateProduct(created.getId(), update);

        assertThat(updated.getPrice()).isEqualByComparingTo("80.00");
        assertThat(updated.getFinalPrice()).isEqualByComparingTo("72.00");
        assertThat(updated.getQuantity()).isEqualTo(100);
    }

    @Test
    void deleteProduct_removesFromDatabase() {
        ProductRequest request = new ProductRequest();
        request.setName("Milk");
        request.setPrice(new BigDecimal("65.00"));
        request.setQuantity(120);
        ProductResponse created = productService.createProduct(request);

        productService.deleteProduct(created.getId());

        assertThatThrownBy(() -> productService.getProductById(created.getId()))
            .isInstanceOf(ProductNotFoundException.class);
    }

    @Test
    void pagination_returnsCorrectPage() {
        for (int i = 1; i <= 25; i++) {
            ProductRequest request = new ProductRequest();
            request.setName("Product " + i);
            request.setPrice(BigDecimal.valueOf(i * 10));
            request.setQuantity(i);
            productService.createProduct(request);
        }

        List<ProductResponse> page1 = productService.getAllProducts(0, 10);
        List<ProductResponse> page2 = productService.getAllProducts(1, 10);
        List<ProductResponse> page3 = productService.getAllProducts(2, 10);

        assertThat(page1).hasSize(10);
        assertThat(page2).hasSize(10);
        assertThat(page3).hasSize(5);
    }
}
