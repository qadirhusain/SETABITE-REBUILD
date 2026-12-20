package com.setabite.backend.shop.entity;

import com.setabite.backend.common.entity.BaseEntity;
import com.setabite.backend.shop.enums.ShopStatus;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Getter
@Setter
@Entity
@Table(name = "shop_profiles")
public class ShopProfile extends BaseEntity {

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "shop_name", length = 120)
    private String shopName;

    @Column(name = "owner_name", length = 100)
    private String ownerName;

    @Column(length = 60)
    private String category;

    @Column(length = 300)
    private String address;

    @Column(length = 100)
    private String state;

    @Column(length = 100)
    private String city;

    @Column(length = 6)
    private String pincode;

    @Column(length = 15)
    private String gstin;

    @Column(name = "google_maps_url", length = 300)
    private String googleMapsUrl;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ShopStatus status = ShopStatus.DRAFT;

    @Column(name = "review_note", length = 500)
    private String reviewNote;

    @Column(name = "submitted_at")
    private Instant submittedAt;

    @Column(name = "reviewed_by")
    private UUID reviewedBy;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    @Column(name = "first_verified_at")
    private Instant firstVerifiedAt;

    @Column(name = "rank_score", nullable = false)
    private int rankScore;

    @Version
    private Long version;
}