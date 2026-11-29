package com.freshcart.auth.service;

import com.freshcart.auth.dto.LoginRequest;
import com.freshcart.auth.dto.LoginResponse;
import com.freshcart.auth.dto.RegisterRequest;
import com.freshcart.auth.dto.RegisterResponse;
import com.freshcart.auth.entity.AuthUser;
import com.freshcart.auth.exception.EmailAlreadyExistsException;
import com.freshcart.auth.exception.InvalidCredentialsException;
import com.freshcart.auth.repository.AuthUserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private AuthUserRepository authUserRepository;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private JwtService jwtService;

    private AuthService authService;

    @BeforeEach
    void setUp() {
        authService = new AuthService(authUserRepository, passwordEncoder, jwtService);
    }

    private RegisterRequest registerRequest() {
        RegisterRequest request = new RegisterRequest();
        request.setName("Raj");
        request.setEmail("raj@example.com");
        request.setPassword("secret1");
        return request;
    }

    @Test
    void register_alwaysCreatesCustomerRole() {
        when(authUserRepository.existsByEmail(anyString())).thenReturn(false);
        when(passwordEncoder.encode(anyString())).thenReturn("encoded");
        when(authUserRepository.save(any(AuthUser.class))).thenAnswer(invocation -> {
            AuthUser user = invocation.getArgument(0);
            user.setId(3L);
            return user;
        });

        RegisterResponse response = authService.register(registerRequest());

        assertNotNull(response);
        assertEquals("raj@example.com", response.getEmail());
        assertEquals("CUSTOMER", response.getRole());
        verify(authUserRepository).save(any(AuthUser.class));
    }

    @Test
    void register_duplicateEmail_rejects() {
        when(authUserRepository.existsByEmail("raj@example.com")).thenReturn(true);

        assertThrows(EmailAlreadyExistsException.class, () -> authService.register(registerRequest()));
        verify(authUserRepository, never()).save(any(AuthUser.class));
    }

    @Test
    void login_validCredentials_returnsToken() {
        AuthUser user = new AuthUser();
        user.setId(3L);
        user.setEmail("raj@example.com");
        user.setPassword("encoded");
        user.setRole("CUSTOMER");
        user.setEnabled(Boolean.TRUE);

        when(authUserRepository.findByEmail("raj@example.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("secret1", "encoded")).thenReturn(true);
        when(jwtService.generateToken("raj@example.com", "CUSTOMER", 3L)).thenReturn("jwt-token");
        when(jwtService.getExpiration()).thenReturn(3600L);

        LoginRequest login = new LoginRequest();
        login.setEmail("raj@example.com");
        login.setPassword("secret1");

        LoginResponse response = authService.login(login);

        assertNotNull(response);
        assertEquals("jwt-token", response.getToken());
        assertEquals("CUSTOMER", response.getRole());
        assertEquals(3L, response.getUserId());
    }

    @Test
    void login_wrongPassword_throws() {
        AuthUser user = new AuthUser();
        user.setEmail("raj@example.com");
        user.setPassword("encoded");
        user.setRole("CUSTOMER");
        user.setEnabled(Boolean.TRUE);

        when(authUserRepository.findByEmail("raj@example.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("wrong", "encoded")).thenReturn(false);

        LoginRequest login = new LoginRequest();
        login.setEmail("raj@example.com");
        login.setPassword("wrong");

        assertThrows(InvalidCredentialsException.class, () -> authService.login(login));
    }
}