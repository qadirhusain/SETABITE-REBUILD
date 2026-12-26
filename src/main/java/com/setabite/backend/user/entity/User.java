package com.setabite.backend.user.entity;

import com.setabite.backend.common.entity.BaseEntity;
import com.setabite.backend.user.enums.Role;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Getter
@Setter
@Entity
@Table(name = "users")
public class User extends BaseEntity {

    @Column(name = "full_name", nullable = false, length = 100)
    private String fullName;

    @Column(nullable = false, length = 254)
    private String email;

    @Column(nullable = false, length = 15)
    private String phone;

    // null = Google-only account (password abhi set nahi kiya)
    @Column(name = "password_hash", length = 100)
    private String passwordHash;

    // Google ka permanent user id; email badal sakti hai, sub nahi
    @Column(name = "google_sub", length = 255)
    private String googleSub;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Role role;

    @Column(nullable = false, length = 100)
    private String city;

    @Column(name = "email_verified", nullable = false)
    private boolean emailVerified;

    @Column(name = "disabled_at")
    private Instant disabledAt;

    @Column(name = "disabled_by")
    private UUID disabledBy;

    @Column(name = "disabled_reason", length = 255)
    private String disabledReason;

    @Column(length = 100)
    private String state;

    @Column(name = "terms_accepted_at")
    private Instant termsAcceptedAt;

    @Column(name = "adult_confirmed_at")
    private Instant adultConfirmedAt;

    @Column(name = "deletion_requested_at")
    private Instant deletionRequestedAt;

    // personal data mit chuka hai (row hisaab ke liye rehti hai)
    @Column(name = "deleted_at")
    private Instant deletedAt;

    public boolean isDisabled() {
        return disabledAt != null;
    }
}