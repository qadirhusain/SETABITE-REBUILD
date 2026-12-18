package com.setabite.backend.influencer.entity;

import com.setabite.backend.common.entity.BaseEntity;
import com.setabite.backend.influencer.enums.InfluencerStatus;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Getter
@Setter
@Entity
@Table(name = "influencer_profiles")
public class InfluencerProfile extends BaseEntity {

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(length = 100)
    private String state;

    @Column(length = 100)
    private String city;

    @Column(length = 50)
    private String niche;

    @Column(length = 100)
    private String languages;

    @Column(length = 500)
    private String bio;

    @Column(name = "fee_per_video_paise")
    private Long feePerVideoPaise;

    @Column(name = "upi_id", length = 100)
    private String upiId;

    @Column(name = "photo_key", length = 255)
    private String photoKey;

    @Column(name = "photo_content_type", length = 50)
    private String photoContentType;

    @Column(name = "photo_updated_at")
    private Instant photoUpdatedAt;

    @Column(name = "instagram_username", length = 30)
    private String instagramUsername;

    @Column(name = "verify_code", length = 20)
    private String verifyCode;

    @Column(name = "verify_code_expires_at")
    private Instant verifyCodeExpiresAt;

    @Column(name = "instagram_verified_at")
    private Instant instagramVerifiedAt;

    @Column(name = "followers_count")
    private Long followersCount;

    @Column(name = "followers_checked_at")
    private Instant followersCheckedAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private InfluencerStatus status = InfluencerStatus.DRAFT;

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

    @Column(name = "is_admin_pick", nullable = false)
    private boolean adminPick;

    // do admin ek saath action karein toh doosra save fail (409)
    @Version
    private Long version;
}