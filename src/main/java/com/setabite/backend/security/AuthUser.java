package com.setabite.backend.security;

import com.setabite.backend.user.enums.Role;

import java.util.UUID;

public record AuthUser(UUID id, Role role) {
}
