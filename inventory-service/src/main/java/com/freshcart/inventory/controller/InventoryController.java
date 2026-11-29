package com.freshcart.inventory.controller;

import com.freshcart.inventory.dto.InventoryResponse;
import com.freshcart.inventory.dto.ReserveRequest;
import com.freshcart.inventory.dto.RestockRequest;
import com.freshcart.inventory.entity.Inventory;
import com.freshcart.inventory.service.InventoryService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/inventory")
public class InventoryController {

    private final InventoryService inventoryService;

    public InventoryController(InventoryService inventoryService) {
        this.inventoryService = inventoryService;
    }

    @PostMapping
    public ResponseEntity<InventoryResponse> addInventory(@Valid @RequestBody Inventory inventory) {
        return ResponseEntity.status(HttpStatus.CREATED).body(inventoryService.addInventory(inventory));
    }

    @GetMapping("/{productId}")
    public ResponseEntity<InventoryResponse> getInventory(
            @PathVariable Long productId,
            @RequestParam(defaultValue = "VJA-01") String storeId) {
        return ResponseEntity.ok(inventoryService.getInventoryByProduct(productId, storeId));
    }

    @GetMapping
    public ResponseEntity<List<InventoryResponse>> getAllInventory(
            @RequestParam(defaultValue = "VJA-01") String storeId) {
        return ResponseEntity.ok(inventoryService.getAllInventory(storeId));
    }

    @PostMapping("/reserve")
    public ResponseEntity<InventoryResponse> reserveStock(@Valid @RequestBody ReserveRequest request) {
        return ResponseEntity.ok(inventoryService.reserveStock(request));
    }

    @PostMapping("/release")
    public ResponseEntity<InventoryResponse> releaseStock(@Valid @RequestBody ReserveRequest request) {
        return ResponseEntity.ok(inventoryService.releaseStock(request));
    }

    @PostMapping("/confirm")
    public ResponseEntity<InventoryResponse> confirmReservation(@Valid @RequestBody ReserveRequest request) {
        return ResponseEntity.ok(inventoryService.confirmReservation(request));
    }

    @PutMapping("/restock")
    public ResponseEntity<InventoryResponse> restock(@Valid @RequestBody RestockRequest request) {
        return ResponseEntity.ok(inventoryService.restock(request));
    }

    @GetMapping("/low-stock")
    public ResponseEntity<List<InventoryResponse>> getLowStock() {
        return ResponseEntity.ok(inventoryService.getLowStock());
    }

    @GetMapping("/expiring")
    public ResponseEntity<List<InventoryResponse>> getExpiringSoon(@RequestParam(defaultValue = "7") int days) {
        return ResponseEntity.ok(inventoryService.getExpiringSoon(days));
    }

    @DeleteMapping("/{productId}")
    public ResponseEntity<Void> deleteInventory(
            @PathVariable Long productId,
            @RequestParam(defaultValue = "VJA-01") String storeId) {
        inventoryService.deleteInventory(productId, storeId);
        return ResponseEntity.noContent().build();
    }
}
