package com.freshcart.auth.config;

import com.freshcart.auth.entity.AuthUser;
import com.freshcart.auth.repository.AuthUserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.password.PasswordEncoder;

@Configuration
public class DataSeeder {

    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);

    @Bean
    CommandLineRunner seedUsers(AuthUserRepository authUserRepository, PasswordEncoder passwordEncoder) {
        return args -> {
            if (authUserRepository.count() == 0) {
                seedUser(authUserRepository, passwordEncoder, "admin@freshcart.com", "admin123", "ADMIN");
                seedUser(authUserRepository, passwordEncoder, "manager@freshcart.com", "manager123", "STORE_MANAGER");
                seedUser(authUserRepository, passwordEncoder, "raj@gmail.com", "123456", "CUSTOMER");
                log.info("Seeded default users (admin / manager / customer)");
            }
        };
    }

    private void seedUser(AuthUserRepository repo, PasswordEncoder encoder,
                          String email, String rawPassword, String role) {
        AuthUser user = new AuthUser();
        user.setEmail(email);
        user.setPassword(encoder.encode(rawPassword));
        user.setRole(role);
        repo.save(user);
    }
}
