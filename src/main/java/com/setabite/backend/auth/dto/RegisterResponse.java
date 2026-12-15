package com.setabite.backend.auth.dto;

import com.setabite.backend.user.dto.UserResponse;

public record RegisterResponse(String message, UserResponse user) {
}