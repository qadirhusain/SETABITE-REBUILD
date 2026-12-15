package com.setabite.backend.auth.dto;

import com.setabite.backend.user.dto.UserResponse;

public record AuthResponse(String accessToken, String tokenType, long expiresIn, UserResponse user) {
}