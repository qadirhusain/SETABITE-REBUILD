package com.setabite.backend.user.dto;

import com.setabite.backend.user.enums.Role;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Getter
@Setter
public class UserResponse {
    private UUID id;
    private String fullName;
    private String email;
    private String phone;
    private Role role;
    private String city;
    private String state;
    private boolean emailVerified;
    private Instant createdAt;
}