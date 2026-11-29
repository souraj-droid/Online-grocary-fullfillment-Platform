package com.freshcart.inventory.service;

import com.freshcart.inventory.dto.InventoryResponse;
import com.freshcart.inventory.dto.ReserveRequest;
import com.freshcart.inventory.dto.RestockRequest;
import com.freshcart.inventory.entity.Inventory;
import com.freshcart.inventory.exception.InsufficientStockException;
import com.freshcart.inventory.exception.InventoryNotFoundException;
import com.freshcart.inventory.repository.InventoryRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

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
class InventoryServiceIntegrationTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine")
        .withDatabaseName("inventorydb")
        .withUsername("test")
        .withPassword("test");

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @Autowired
    private InventoryRepository inventoryRepository;

    @Autowired
    private InventoryService inventoryService;

    @BeforeEach
    void setUp() {
        inventoryRepository.deleteAll();
    }

    @AfterEach
    void tearDown() {
        inventoryRepository.deleteAll();
    }

    @Test
    void reserveStock_decreasesAvailableIncreasesReserved() {
        Inventory inv = new Inventory();
        inv.setProductId(1L);
        inv.setStoreId("VJA-01");
        inv.setAvailableQuantity(100);
        inv.setReservedQuantity(0);
        inv.setReorderLevel(20);
        inventoryRepository.save(inv);

        ReserveRequest request = new ReserveRequest();
        request.setProductId(1L);
        request.setQuantity(10);
        request.setStoreId("VJA-01");

        InventoryResponse response = inventoryService.reserveStock(request);

        assertThat(response.getAvailableQuantity()).isEqualTo(90);
        assertThat(response.getReservedQuantity()).isEqualTo(10);
    }

    @Test
    void reserveStock_insufficientQuantity_throws() {
        Inventory inv = new Inventory();
        inv.setProductId(1L);
        inv.setStoreId("VJA-01");
        inv.setAvailableQuantity(5);
        inv.setReservedQuantity(0);
        inv.setReorderLevel(20);
        inventoryRepository.save(inv);

        ReserveRequest request = new ReserveRequest();
        request.setProductId(1L);
        request.setQuantity(10);
        request.setStoreId("VJA-01");

        assertThatThrownBy(() -> inventoryService.reserveStock(request))
            .isInstanceOf(InsufficientStockException.class);
    }

    @Test
    void releaseStock_increasesAvailableDecreasesReserved() {
        Inventory inv = new Inventory();
        inv.setProductId(1L);
        inv.setStoreId("VJA-01");
        inv.setAvailableQuantity(80);
        inv.setReservedQuantity(20);
        inv.setReorderLevel(20);
        inventoryRepository.save(inv);

        ReserveRequest request = new ReserveRequest();
        request.setProductId(1L);
        request.setQuantity(10);
        request.setStoreId("VJA-01");

        InventoryResponse response = inventoryService.releaseStock(request);

        assertThat(response.getAvailableQuantity()).isEqualTo(90);
        assertThat(response.getReservedQuantity()).isEqualTo(10);
    }

    @Test
    void confirmReservation_decreasesReservedOnly() {
        Inventory inv = new Inventory();
        inv.setProductId(1L);
        inv.setStoreId("VJA-01");
        inv.setAvailableQuantity(80);
        inv.setReservedQuantity(20);
        inv.setReorderLevel(20);
        inventoryRepository.save(inv);

        ReserveRequest request = new ReserveRequest();
        request.setProductId(1L);
        request.setQuantity(10);
        request.setStoreId("VJA-01");

        InventoryResponse response = inventoryService.confirmReservation(request);

        assertThat(response.getAvailableQuantity()).isEqualTo(80);
        assertThat(response.getReservedQuantity()).isEqualTo(10);
    }

    @Test
    void restock_increasesAvailableQuantity() {
        Inventory inv = new Inventory();
        inv.setProductId(1L);
        inv.setStoreId("VJA-01");
        inv.setAvailableQuantity(10);
        inv.setReservedQuantity(0);
        inv.setReorderLevel(20);
        inventoryRepository.save(inv);

        RestockRequest request = new RestockRequest();
        request.setProductId(1L);
        request.setQuantity(50);
        request.setStoreId("VJA-01");

        InventoryResponse response = inventoryService.restock(request);

        assertThat(response.getAvailableQuantity()).isEqualTo(60);
    }

    @Test
    void restock_createsNewIfNotExists() {
        RestockRequest request = new RestockRequest();
        request.setProductId(99L);
        request.setQuantity(50);
        request.setStoreId("VJA-01");

        InventoryResponse response = inventoryService.restock(request);

        assertThat(response.getProductId()).isEqualTo(99L);
        assertThat(response.getAvailableQuantity()).isEqualTo(50);
    }

    @Test
    void getLowStock_returnsItemsBelowReorderLevel() {
        Inventory low = new Inventory();
        low.setProductId(1L);
        low.setStoreId("VJA-01");
        low.setAvailableQuantity(5);
        low.setReservedQuantity(0);
        low.setReorderLevel(20);
        inventoryRepository.save(low);

        Inventory ok = new Inventory();
        ok.setProductId(2L);
        ok.setStoreId("VJA-01");
        ok.setAvailableQuantity(100);
        ok.setReservedQuantity(0);
        ok.setReorderLevel(20);
        inventoryRepository.save(ok);

        List<InventoryResponse> lowStock = inventoryService.getLowStock();

        assertThat(lowStock).hasSize(1);
        assertThat(lowStock.get(0).getProductId()).isEqualTo(1L);
    }

    @Test
    void getInventoryByProduct_notFound_throws() {
        assertThatThrownBy(() -> inventoryService.getInventoryByProduct(999L, "VJA-01"))
            .isInstanceOf(InventoryNotFoundException.class);
    }
}
