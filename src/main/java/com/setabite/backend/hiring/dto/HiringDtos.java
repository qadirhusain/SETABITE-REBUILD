package com.setabite.backend.hiring.dto;

import com.setabite.backend.hiring.enums.HireStatus;
import com.setabite.backend.hiring.enums.OrderStatus;
import com.setabite.backend.hiring.enums.ServiceType;
import com.setabite.backend.hiring.enums.VideoStatus;
import com.setabite.backend.hiring.enums.WorkStatus;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class HiringDtos {

    private HiringDtos() {
    }

    // ---- requests ----
    public record CreateOrderRequest(@NotNull UUID planId) {
    }

    public record CreateHireRequest(@NotNull UUID influencerId,
                                    @Min(1) @Max(100) int videoCount,
                                    @NotBlank @Size(max = 1000) String brief) {
    }

    public record ReasonRequest(@Size(max = 300) String reason) {
    }

    public record RequiredReasonRequest(@NotBlank @Size(max = 300) String reason) {
    }

    public record DisputeRequest(@NotBlank @Size(max = 500) String note) {
    }

    public record ExtendRequest(@NotNull Instant newExpiresAt, @NotBlank @Size(max = 300) String reason) {
    }

    public record ServicePatchRequest(WorkStatus status, @Size(max = 4000) String details,
                                      @Size(max = 500) String deliveredUrl, Instant dueAt) {
    }

    public record TravelRequest(@Min(0) long travelPaise) {
    }

    public record ReassignRequest(@NotNull UUID influencerId, @NotBlank @Size(max = 300) String reason,
                                  boolean clientConsent) {
    }

    public enum DisputeDecision {COMPLETE, CANCEL}

    public record ResolveDisputeRequest(@NotNull DisputeDecision decision, @NotBlank @Size(max = 300) String note) {
    }

    public record VideoLinksRequest(@Size(max = 500) String rawUrl, @Size(max = 500) String previewUrl) {
    }

    public record ShootDoneRequest(@Size(max = 500) String rawUrl) {
    }

    public record IssueRequest(@NotBlank @Size(max = 500) String note) {
    }

    public record PostRequest(@NotBlank @Size(max = 300) String reelUrl) {
    }

    public record AdsPatchRequest(WorkStatus adsStatus, @Min(0) Long viewsDelivered) {
    }

    // ---- views ----
    public record ServiceView(UUID id, ServiceType type, WorkStatus status, String details, Instant dueAt,
                              String deliveredUrl, boolean hasLogo) {
    }

    public record OrderView(UUID id, UUID shopId, String shopName, UUID planId, String planName, long pricePaise,
                            int videoCount, int creditsLeft, int viewsPerVideo, boolean websiteIncluded,
                            long perVideoCapPaise, int maxPerInfluencer, OrderStatus status, Instant startsAt,
                            Instant expiresAt, Instant createdAt, List<ServiceView> services) {
    }

    public record VideoView(UUID id, VideoStatus status, String rawUrl, String previewUrl, String issueNote,
                            Instant readyAt, Instant approveBy, Instant approvedAt, String reelUrl, Instant postedAt,
                            WorkStatus adsStatus, long viewsDelivered) {
    }

    public record HireRequestView(UUID id, UUID orderId, UUID influencerId, String influencerName,
                                  String influencerCity, UUID shopId, String shopName, String shopCity,
                                  int videoCount, long ratePaise, long extraPaise, Long travelPaise,
                                  Long extraPayablePaise, boolean otherCity, String brief, HireStatus status,
                                  Instant respondBy, Instant payBy, Instant acceptedAt, Instant completedAt,
                                  String disputeNote, String cancelReason, UUID reassignedFromId, Instant createdAt,
                                  List<VideoView> videos) {
    }

    public record EarningItem(UUID hireRequestId, String shopName, HireStatus requestStatus, int videoCount,
                              int approvedVideos, long ratePaise, Long travelPaise, long earnedPaise,
                              String payoutStatus) {
    }

    public record EarningsView(long earnedPaise, long completedRequests, List<EarningItem> items) {
    }
}