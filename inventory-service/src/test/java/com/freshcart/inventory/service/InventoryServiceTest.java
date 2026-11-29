package com.freshcart.inventory.service;

import com.freshcart.inventory.dto.InventoryResponse;
import com.freshcart.inventory.dto.ReserveRequest;
import com.freshcart.inventory.dto.RestockRequest;
import com.freshcart.inventory.entity.Inventory;
import com.freshcart.inventory.exception.InsufficientStockException;
import com.freshcart.inventory.exception.InventoryNotFoundException;
import com.freshcart.inventory.repository.InventoryRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InventoryServiceTest {

    @Mock
    private InventoryRepository inventoryRepository;

    private InventoryService inventoryService;

    @BeforeEach
    void setUp() {
        inventoryService = new InventoryService(inventoryRepository);
    }

    private Inventory sampleInventory() {
        Inventory inventory = new Inventory();
        inventory.setId(1L);
        inventory.setProductId(1L);
        inventory.setStoreId("VJA-01");
        inventory.setAvailableQuantity(10);
        inventory.setReservedQuantity(0);
        inventory.setReorderLevel(5);
        return inventory;
    }

    private ReserveRequest reserveRequest(int quantity) {
        ReserveRequest request = new ReserveRequest();
        request.setProductId(1L);
        request.setQuantity(quantity);
        request.setStoreId("VJA-01");
        return request;
    }

    @Test
    void reserveStock_movesStockFromAvailableToReserved() {
        Inventory inventory = sampleInventory();
        when(inventoryRepository.findByProductIdAndStoreIdForUpdate(1L, "VJA-01"))
                .thenReturn(Optional.of(inventory));
        when(inventoryRepository.save(any(Inventory.class))).thenAnswer(invocation -> invocation.getArgument(0));

        InventoryResponse response = inventoryService.reserveStock(reserveRequest(3));

        assertEquals(7, response.getAvailableQuantity());
        assertEquals(3, response.getReservedQuantity());
    }

    @Test
    void reserveStock_insufficientStock_throws() {
        Inventory inventory = sampleInventory();
        inventory.setAvailableQuantity(2);
        when(inventoryRepository.findByProductIdAndStoreIdForUpdate(1L, "VJA-01"))
                .thenReturn(Optional.of(inventory));

        assertThrows(InsufficientStockException.class, () -> inventoryService.reserveStock(reserveRequest(5)));
    }

    @Test
    void reserveStock_inventoryMissing_throws() {
        when(inventoryRepository.findByProductIdAndStoreIdForUpdate(1L, "VJA-01"))
                .thenReturn(Optional.empty());

        assertThrows(InventoryNotFoundException.class, () -> inventoryService.reserveStock(reserveRequest(1)));
    }

    @Test
    void releaseStock_returnsStockToAvailable() {
        Inventory inventory = sampleInventory();
        inventory.setAvailableQuantity(7);
        inventory.setReservedQuantity(3);
        when(inventoryRepository.findByProductIdAndStoreIdForUpdate(1L, "VJA-01"))
                .thenReturn(Optional.of(inventory));
        when(inventoryRepository.save(any(Inventory.class))).thenAnswer(invocation -> invocation.getArgument(0));

        InventoryResponse response = inventoryService.releaseStock(reserveRequest(3));

        assertEquals(10, response.getAvailableQuantity());
        assertEquals(0, response.getReservedQuantity());
    }

    @Test
    void restock_createsInventoryWhenAbsent() {
        when(inventoryRepository.findByProductIdAndStoreIdForUpdate(2L, "VJA-01"))
                .thenReturn(Optional.empty());
        when(inventoryRepository.save(any(Inventory.class))).thenAnswer(invocation -> invocation.getArgument(0));

        RestockRequest request = new RestockRequest();
        request.setProductId(2L);
        request.setQuantity(20);
        request.setStoreId("VJA-01");

        InventoryResponse response = inventoryService.restock(request);

        assertEquals(20, response.getAvailableQuantity());
        assertEquals(10, response.getReorderLevel());
    }
}