package com.setabite.backend.auth.dto;

public record AuthResult(AuthResponse body, String refreshToken) {
}