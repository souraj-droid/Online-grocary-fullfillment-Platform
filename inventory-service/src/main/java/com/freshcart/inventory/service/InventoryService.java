package com.freshcart.inventory.service;

import com.freshcart.inventory.dto.InventoryResponse;
import com.freshcart.inventory.dto.ReserveRequest;
import com.freshcart.inventory.dto.RestockRequest;
import com.freshcart.inventory.entity.Inventory;
import com.freshcart.inventory.exception.InsufficientStockException;
import com.freshcart.inventory.exception.InventoryNotFoundException;
import com.freshcart.inventory.repository.InventoryRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

@Service
public class InventoryService {

    private static final Logger log = LoggerFactory.getLogger(InventoryService.class);

    private final InventoryRepository inventoryRepository;

    public InventoryService(InventoryRepository inventoryRepository) {
        this.inventoryRepository = inventoryRepository;
    }

    public InventoryResponse addInventory(Inventory inventory) {
        Inventory saved = inventoryRepository.save(inventory);
        log.info("Inventory added for product {} in store {}", saved.getProductId(), saved.getStoreId());
        return mapToResponse(saved);
    }

    public InventoryResponse getInventoryByProduct(Long productId, String storeId) {
        Inventory inventory = inventoryRepository.findByProductIdAndStoreId(productId, storeId)
                .orElseThrow(() -> new InventoryNotFoundException(
                        "Inventory for product " + productId + " in store " + storeId + " not found"));
        return mapToResponse(inventory);
    }

    public List<InventoryResponse> getAllInventory(String storeId) {
        return inventoryRepository.findByStoreId(storeId).stream().map(this::mapToResponse).toList();
    }

    @Transactional
    public InventoryResponse reserveStock(ReserveRequest request) {
        Inventory inventory = inventoryRepository
                .findByProductIdAndStoreIdForUpdate(request.getProductId(), request.getStoreId())
                .orElseThrow(() -> new InventoryNotFoundException(
                        "Inventory for product " + request.getProductId() + " not found"));

        if (inventory.getAvailableQuantity() < request.getQuantity()) {
            log.warn("Insufficient stock for product {}: requested {}, available {}",
                    request.getProductId(), request.getQuantity(), inventory.getAvailableQuantity());
            throw new InsufficientStockException(
                    "Insufficient stock for product " + request.getProductId() +
                    ". Available: " + inventory.getAvailableQuantity());
        }

        inventory.setAvailableQuantity(inventory.getAvailableQuantity() - request.getQuantity());
        inventory.setReservedQuantity(inventory.getReservedQuantity() + request.getQuantity());
        Inventory updated = inventoryRepository.save(inventory);
        log.info("Reserved {} units of product {}", request.getQuantity(), request.getProductId());
        return mapToResponse(updated);
    }

    @Transactional
    public InventoryResponse releaseStock(ReserveRequest request) {
        Inventory inventory = inventoryRepository
                .findByProductIdAndStoreIdForUpdate(request.getProductId(), request.getStoreId())
                .orElseThrow(() -> new InventoryNotFoundException(
                        "Inventory for product " + request.getProductId() + " not found"));

        inventory.setReservedQuantity(Math.max(0, inventory.getReservedQuantity() - request.getQuantity()));
        inventory.setAvailableQuantity(inventory.getAvailableQuantity() + request.getQuantity());
        Inventory updated = inventoryRepository.save(inventory);
        log.info("Released {} units of product {}", request.getQuantity(), request.getProductId());
        return mapToResponse(updated);
    }

    @Transactional
    public InventoryResponse confirmReservation(ReserveRequest request) {
        Inventory inventory = inventoryRepository
                .findByProductIdAndStoreIdForUpdate(request.getProductId(), request.getStoreId())
                .orElseThrow(() -> new InventoryNotFoundException(
                        "Inventory for product " + request.getProductId() + " not found"));

        inventory.setReservedQuantity(Math.max(0, inventory.getReservedQuantity() - request.getQuantity()));
        Inventory updated = inventoryRepository.save(inventory);
        log.info("Confirmed reservation: removed {} reserved units of product {}",
                request.getQuantity(), request.getProductId());
        return mapToResponse(updated);
    }

    @Transactional
    public InventoryResponse restock(RestockRequest request) {
        Inventory inventory = inventoryRepository
                .findByProductIdAndStoreIdForUpdate(request.getProductId(), request.getStoreId())
                .orElseGet(() -> {
                    Inventory newInv = new Inventory();
                    newInv.setProductId(request.getProductId());
                    newInv.setStoreId(request.getStoreId());
                    newInv.setAvailableQuantity(0);
                    newInv.setReservedQuantity(0);
                    newInv.setReorderLevel(10);
                    return newInv;
                });

        inventory.setAvailableQuantity(inventory.getAvailableQuantity() + request.getQuantity());
        Inventory updated = inventoryRepository.save(inventory);
        log.info("Restocked {} units of product {}", request.getQuantity(), request.getProductId());
        return mapToResponse(updated);
    }

    public List<InventoryResponse> getLowStock() {
        return inventoryRepository.findLowStock().stream().map(this::mapToResponse).toList();
    }

    public List<InventoryResponse> getExpiringSoon(int days) {
        LocalDate cutoff = LocalDate.now().plusDays(days);
        return inventoryRepository.findExpiringBefore(cutoff).stream().map(this::mapToResponse).toList();
    }

    public void deleteInventory(Long productId, String storeId) {
        Inventory inventory = inventoryRepository.findByProductIdAndStoreId(productId, storeId)
                .orElseThrow(() -> new InventoryNotFoundException("Inventory not found"));
        inventoryRepository.delete(inventory);
    }

    public InventoryResponse mapToResponse(Inventory inventory) {
        String status = "OK";
        if (inventory.getAvailableQuantity() <= inventory.getReorderLevel()) {
            status = "LOW_STOCK";
        } else if (inventory.getExpiryDate() != null
                && inventory.getExpiryDate().minusDays(3).isBefore(LocalDate.now())) {
            status = "EXPIRING_SOON";
        }
        return new InventoryResponse(
                inventory.getId(),
                inventory.getProductId(),
                inventory.getStoreId(),
                inventory.getAvailableQuantity(),
                inventory.getReservedQuantity(),
                inventory.getReorderLevel(),
                inventory.getExpiryDate(),
                inventory.getLastUpdated(),
                status
        );
    }
}
