package com.freshcart.auth.service;

import com.freshcart.auth.dto.LoginRequest;
import com.freshcart.auth.dto.LoginResponse;
import com.freshcart.auth.dto.RegisterRequest;
import com.freshcart.auth.dto.RegisterResponse;
import com.freshcart.auth.entity.AuthUser;
import com.freshcart.auth.exception.EmailAlreadyExistsException;
import com.freshcart.auth.exception.InvalidCredentialsException;
import com.freshcart.auth.repository.AuthUserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    private final AuthUserRepository authUserRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public AuthService(AuthUserRepository authUserRepository,
                       PasswordEncoder passwordEncoder,
                       JwtService jwtService) {
        this.authUserRepository = authUserRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    public RegisterResponse register(RegisterRequest request) {
        if (authUserRepository.existsByEmail(request.getEmail())) {
            throw new EmailAlreadyExistsException("Email already registered: " + request.getEmail());
        }

        AuthUser user = new AuthUser();
        user.setEmail(request.getEmail());
        user.setPassword(passwordEncoder.encode(request.getPassword()));
        // Public self-registration always creates a CUSTOMER; elevated roles are
        // assigned only by an administrator (prevents privilege escalation).
        user.setRole("CUSTOMER");

        AuthUser saved = authUserRepository.save(user);
        log.info("User registered successfully: {}", saved.getEmail());

        return new RegisterResponse(saved.getId(), saved.getEmail(), saved.getRole(), "Registration successful");
    }

    public LoginResponse login(LoginRequest request) {
        AuthUser user = authUserRepository.findByEmail(request.getEmail())
                .orElseThrow(() -> new InvalidCredentialsException("Invalid email or password"));

        if (!passwordEncoder.matches(request.getPassword(), user.getPassword())) {
            throw new InvalidCredentialsException("Invalid email or password");
        }

        if (!user.getEnabled()) {
            throw new InvalidCredentialsException("Account is disabled");
        }

        String token = jwtService.generateToken(user.getEmail(), user.getRole(), user.getId());
        log.info("User logged in: {}", user.getEmail());

        return new LoginResponse(token, jwtService.getExpiration(), user.getRole(),
                user.getId(), user.getEmail(), user.getEmail().split("@")[0]);
    }

    public boolean validateToken(String token) {
        try {
            String email = jwtService.extractEmail(token);
            return authUserRepository.findByEmail(email).isPresent();
        } catch (Exception e) {
            return false;
        }
    }
}
