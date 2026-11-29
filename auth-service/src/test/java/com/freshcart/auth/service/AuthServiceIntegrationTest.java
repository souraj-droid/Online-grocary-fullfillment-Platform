package com.freshcart.auth.service;

import com.freshcart.auth.dto.LoginRequest;
import com.freshcart.auth.dto.LoginResponse;
import com.freshcart.auth.dto.RegisterRequest;
import com.freshcart.auth.dto.RegisterResponse;
import com.freshcart.auth.entity.AuthUser;
import com.freshcart.auth.exception.EmailAlreadyExistsException;
import com.freshcart.auth.exception.InvalidCredentialsException;
import com.freshcart.auth.repository.AuthUserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Testcontainers
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.NONE,
    properties = {
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.datasource.username=test",
        "spring.datasource.password=test",
        "app.jwt.secret=dGhpc0lzYVZlcnlTZWNyZXRLZXlGb3JGcmVzaENhcnRKd3RBdXRoZW50aWNhdGlvbjIwMjY=",
        "app.jwt.expiration=3600"
    }
)
class AuthServiceIntegrationTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine")
        .withDatabaseName("authdb")
        .withUsername("test")
        .withPassword("test");

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @Autowired
    private AuthUserRepository authUserRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private AuthService authService;

    @BeforeEach
    void setUp() {
        authUserRepository.deleteAll();
    }

    @AfterEach
    void tearDown() {
        authUserRepository.deleteAll();
    }

    @Test
    void register_createsUserWithCustomerRole() {
        RegisterRequest request = new RegisterRequest();
        request.setName("Raj");
        request.setEmail("raj@example.com");
        request.setPassword("secret123");

        RegisterResponse response = authService.register(request);

        assertThat(response.getEmail()).isEqualTo("raj@example.com");
        assertThat(response.getRole()).isEqualTo("CUSTOMER");
        assertThat(response.getId()).isNotNull();

        // Verify password is BCrypt-hashed in DB
        AuthUser saved = authUserRepository.findByEmail("raj@example.com").orElseThrow();
        assertThat(passwordEncoder.matches("secret123", saved.getPassword())).isTrue();
    }

    @Test
    void register_duplicateEmail_throws() {
        AuthUser existing = new AuthUser();
        existing.setEmail("dup@example.com");
        existing.setPassword(passwordEncoder.encode("password"));
        existing.setRole("CUSTOMER");
        existing.setEnabled(true);
        authUserRepository.save(existing);

        RegisterRequest request = new RegisterRequest();
        request.setName("Dup");
        request.setEmail("dup@example.com");
        request.setPassword("secret123");

        assertThatThrownBy(() -> authService.register(request))
            .isInstanceOf(EmailAlreadyExistsException.class);
    }

    @Test
    void login_validCredentials_returnsToken() {
        AuthUser user = new AuthUser();
        user.setEmail("login@example.com");
        user.setPassword(passwordEncoder.encode("password123"));
        user.setRole("CUSTOMER");
        user.setEnabled(true);
        authUserRepository.save(user);

        LoginRequest request = new LoginRequest();
        request.setEmail("login@example.com");
        request.setPassword("password123");

        LoginResponse response = authService.login(request);

        assertThat(response.getToken()).isNotBlank();
        assertThat(response.getRole()).isEqualTo("CUSTOMER");
        assertThat(response.getEmail()).isEqualTo("login@example.com");
    }

    @Test
    void login_wrongPassword_throws() {
        AuthUser user = new AuthUser();
        user.setEmail("login@example.com");
        user.setPassword(passwordEncoder.encode("password123"));
        user.setRole("CUSTOMER");
        user.setEnabled(true);
        authUserRepository.save(user);

        LoginRequest request = new LoginRequest();
        request.setEmail("login@example.com");
        request.setPassword("wrongpassword");

        assertThatThrownBy(() -> authService.login(request))
            .isInstanceOf(InvalidCredentialsException.class);
    }

    @Test
    void login_disabledAccount_throws() {
        AuthUser user = new AuthUser();
        user.setEmail("disabled@example.com");
        user.setPassword(passwordEncoder.encode("password123"));
        user.setRole("CUSTOMER");
        user.setEnabled(false);
        authUserRepository.save(user);

        LoginRequest request = new LoginRequest();
        request.setEmail("disabled@example.com");
        request.setPassword("password123");

        assertThatThrownBy(() -> authService.login(request))
            .isInstanceOf(InvalidCredentialsException.class);
    }
}
