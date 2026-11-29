package com.freshcart.auth.dto;

public class LoginResponse {

    private String token;
    private String type = "Bearer";
    private long expiresIn;
    private String role;
    private Long userId;
    private String email;
    private String name;

    public LoginResponse(String token, long expiresIn, String role, Long userId, String email, String name) {
        this.token = token;
        this.expiresIn = expiresIn;
        this.role = role;
        this.userId = userId;
        this.email = email;
        this.name = name;
    }

    public String getToken() { return token; }
    public void setToken(String token) { this.token = token; }
    public String getType() { return type; }
    public long getExpiresIn() { return expiresIn; }
    public void setExpiresIn(long expiresIn) { this.expiresIn = expiresIn; }
    public String getRole() { return role; }
    public void setRole(String role) { this.role = role; }
    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
}
