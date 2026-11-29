package com.freshcart.product.config;

import com.freshcart.product.entity.Product;
import com.freshcart.product.repository.ProductRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.math.BigDecimal;
import java.time.LocalDate;

@Configuration
public class DataSeeder {

    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);

    @Bean
    CommandLineRunner seedProducts(ProductRepository productRepository) {
        return args -> {
            if (productRepository.count() == 0) {
                seedProduct(productRepository, "Fresh Milk", "1 litre full cream milk", "Dairy",
                        "Heritage", "65.00", "5", 120, "1L", LocalDate.now().plusDays(3), true);
                seedProduct(productRepository, "Amul Butter", "500g salted butter", "Dairy",
                        "Amul", "280.00", "10", 60, "500g", LocalDate.now().plusDays(15), true);
                seedProduct(productRepository, "Brown Bread", "Whole wheat bread loaf", "Bakery",
                        "Britannia", "45.00", "0", 200, "400g", LocalDate.now().plusDays(2), true);
                seedProduct(productRepository, "Farm Eggs", "Dozen free-range eggs", "Poultry",
                        "FarmFresh", "90.00", "5", 500, "12pcs", LocalDate.now().plusDays(7), true);
                seedProduct(productRepository, "Basmati Rice", "5kg premium basmati rice", "Grains",
                        "India Gate", "650.00", "8", 80, "5kg", null, true);
                seedProduct(productRepository, "Bananas", "Ripe Cavendish bananas", "Fruits",
                        "Local", "60.00", "0", 150, "1kg", LocalDate.now().plusDays(4), true);
                seedProduct(productRepository, "Tomatoes", "Fresh red tomatoes", "Vegetables",
                        "Local", "35.00", "0", 180, "1kg", LocalDate.now().plusDays(5), true);
                seedProduct(productRepository, "Olive Oil", "Extra virgin olive oil", "Oils",
                        "Figaro", "450.00", "15", 40, "1L", LocalDate.now().plusMonths(6), true);
                seedProduct(productRepository, "Greek Yogurt", "Strained Greek yogurt", "Dairy",
                        "Epigamia", "120.00", "0", 90, "400g", LocalDate.now().plusDays(10), true);
                seedProduct(productRepository, "Cold Coffee", "Ready-to-drink cold coffee", "Beverages",
                        "Bru", "80.00", "0", 100, "250ml", LocalDate.now().plusDays(20), true);
                log.info("Seeded 10 sample products");
            }
        };
    }

    private void seedProduct(ProductRepository repo, String name, String desc, String category,
                             String brand, String price, String discount, int qty, String unit,
                             LocalDate expiry, boolean available) {
        Product p = new Product();
        p.setName(name);
        p.setDescription(desc);
        p.setCategory(category);
        p.setBrand(brand);
        p.setPrice(new BigDecimal(price));
        p.setDiscount(new BigDecimal(discount));
        p.setQuantity(qty);
        p.setUnit(unit);
        p.setExpiryDate(expiry);
        p.setIsAvailable(available);
        repo.save(p);
    }
}
