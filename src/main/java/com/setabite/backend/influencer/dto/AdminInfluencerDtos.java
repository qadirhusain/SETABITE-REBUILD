package com.setabite.backend.influencer.dto;

import com.setabite.backend.influencer.dto.InfluencerDtos.ReelResponse;
import com.setabite.backend.influencer.enums.InfluencerStatus;
import jakarta.validation.constraints.*;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class AdminInfluencerDtos {

    private AdminInfluencerDtos() {
    }

    public record ApproveRequest(
            @NotNull Long version,
            @NotNull(message = "Followers count daalo (admin verify karta hai)")
            @Min(0) @Max(1_000_000_000) Long followersCount,
            @Size(max = 50) String niche) {
    }

    public record DecisionRequest(
            @NotNull Long version,
            @NotBlank(message = "Reason zaroori hai") @Size(max = 500) String note) {
    }

    public record PatchRequest(
            @NotNull Long version,
            @Min(0) @Max(1_000_000_000) Long followersCount,
            @Size(max = 50) String niche,
            Boolean adminPick) {
    }

    public record Summary(UUID id, UUID userId, String fullName, String email, InfluencerStatus status,
                          String state, String city, String niche, String instagramUsername,
                          Long followersCount, boolean adminPick, int rankScore, Instant submittedAt,
                          Long version) {
    }

    public record HistoryEntry(UUID adminId, InfluencerStatus fromStatus, InfluencerStatus toStatus,
                               String note, Instant createdAt) {
    }

    public record Detail(Summary summary, String phone, String languages, String bio, Long feePerVideoPaise,
                         String upiId, String verifyCode, Instant verifyCodeExpiresAt, boolean instagramVerified,
                         String reviewNote, boolean hasPhoto, List<ReelResponse> reels,
                         List<HistoryEntry> history) {
    }
}