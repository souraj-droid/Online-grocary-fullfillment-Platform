package com.freshcart.inventory.repository;

import com.freshcart.inventory.entity.Inventory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface InventoryRepository extends JpaRepository<Inventory, Long> {

    Optional<Inventory> findByProductId(Long productId);

    Optional<Inventory> findByProductIdAndStoreId(Long productId, String storeId);

    List<Inventory> findByStoreId(String storeId);

    @Query("SELECT i FROM Inventory i WHERE i.availableQuantity <= i.reorderLevel")
    List<Inventory> findLowStock();

    @Query("SELECT i FROM Inventory i WHERE i.expiryDate IS NOT NULL AND i.expiryDate <= :date")
    List<Inventory> findExpiringBefore(@Param("date") LocalDate date);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT i FROM Inventory i WHERE i.productId = :productId AND i.storeId = :storeId")
    Optional<Inventory> findByProductIdAndStoreIdForUpdate(@Param("productId") Long productId,
                                                           @Param("storeId") String storeId);

    List<Inventory> findByAvailableQuantityLessThan(Integer threshold);
}
