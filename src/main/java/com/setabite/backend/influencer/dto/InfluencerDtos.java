package com.setabite.backend.influencer.dto;

import com.setabite.backend.influencer.enums.InfluencerStatus;
import jakarta.validation.constraints.*;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class InfluencerDtos {

    private InfluencerDtos() {
    }

    public record UpdateProfileRequest(
            @NotBlank(message = "State chuno") @Size(max = 100) String state,
            @NotBlank(message = "City chuno") @Size(max = 100) String city,
            @NotBlank(message = "Niche daalo") @Size(max = 50) String niche,
            @NotBlank(message = "Languages daalo") @Size(max = 100) String languages,
            @NotBlank(message = "Bio daalo") @Size(max = 500, message = "Bio 500 characters se chhoti rakho") String bio,
            @NotNull(message = "Fee per video daalo (paise mein)") @Positive Long feePerVideoPaise,
            @NotBlank(message = "Instagram username daalo") @Size(max = 40) String instagramUsername) {
    }

    public record PayoutDetailsRequest(
            @NotBlank(message = "UPI ID daalo")
            @Pattern(regexp = "^[a-zA-Z0-9.\\-_]{2,64}@[a-zA-Z]{2,32}$", message = "Valid UPI ID daalo (jaise name@upi)")
            String upiId) {
    }

    public record ReelRequest(@NotBlank(message = "Reel link daalo") @Size(max = 300) String url) {
    }

    public record ReelResponse(UUID id, String url, int sortOrder) {
    }

    public record InstagramCodeResponse(String code, Instant expiresAt, String instagramUsername) {
    }

    public record ProfileResponse(
            UUID id,
            InfluencerStatus status,
            String state,
            String city,
            String niche,
            String languages,
            String bio,
            Long feePerVideoPaise,
            String upiId,
            String instagramUsername,
            boolean instagramVerified,
            String verifyCode,
            Instant verifyCodeExpiresAt,
            Long followersCount,
            String reviewNote,
            Instant submittedAt,
            Instant reviewedAt,
            int rankScore,
            boolean hasPhoto,
            Long version,
            List<ReelResponse> reels,
            List<String> missingForSubmit) {
    }
}