package com.freshcart.inventory.config;

import com.freshcart.inventory.entity.Inventory;
import com.freshcart.inventory.repository.InventoryRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.LocalDate;

@Configuration
public class DataSeeder {

    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);

    @Bean
    CommandLineRunner seedInventory(InventoryRepository inventoryRepository) {
        return args -> {
            if (inventoryRepository.count() == 0) {
                seedStock(inventoryRepository, 1L, "VJA-01", 100, 5, 10, LocalDate.now().plusDays(3));
                seedStock(inventoryRepository, 2L, "VJA-01", 50, 0, 10, LocalDate.now().plusDays(15));
                seedStock(inventoryRepository, 3L, "VJA-01", 150, 0, 20, LocalDate.now().plusDays(2));
                seedStock(inventoryRepository, 4L, "VJA-01", 400, 0, 50, LocalDate.now().plusDays(7));
                seedStock(inventoryRepository, 5L, "VJA-01", 60, 0, 10, null);
                seedStock(inventoryRepository, 6L, "VJA-01", 120, 0, 15, LocalDate.now().plusDays(4));
                seedStock(inventoryRepository, 7L, "VJA-01", 15, 0, 10, LocalDate.now().plusDays(5));
                seedStock(inventoryRepository, 8L, "VJA-01", 35, 0, 10, LocalDate.now().plusMonths(6));
                seedStock(inventoryRepository, 9L, "VJA-01", 80, 0, 10, LocalDate.now().plusDays(10));
                seedStock(inventoryRepository, 10L, "VJA-01", 90, 0, 15, LocalDate.now().plusDays(20));
                log.info("Seeded 10 inventory records for store VJA-01");
            }
        };
    }

    private void seedStock(InventoryRepository repo, Long productId, String storeId,
                           int available, int reserved, int reorderLevel, LocalDate expiry) {
        Inventory inv = new Inventory();
        inv.setProductId(productId);
        inv.setStoreId(storeId);
        inv.setAvailableQuantity(available);
        inv.setReservedQuantity(reserved);
        inv.setReorderLevel(reorderLevel);
        inv.setExpiryDate(expiry);
        repo.save(inv);
    }
}
