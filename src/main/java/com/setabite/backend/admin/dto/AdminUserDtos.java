package com.setabite.backend.admin.dto;

import com.setabite.backend.user.enums.Role;

import java.time.Instant;
import java.util.UUID;

public final class AdminUserDtos {

    private AdminUserDtos() {
    }

    public enum AccountState { ACTIVE, UNVERIFIED, DISABLED, DELETION_REQUESTED, DELETED }

    public record UserSummary(UUID id, String fullName, String email, String phone, Role role, String state,
                              String city, AccountState accountState, Instant createdAt) {
    }

    public record InfluencerInfo(UUID id, String status, String instagramUsername, Long feePerVideoPaise,
                                 Long followersCount, long openRequests, long pendingPayouts) {
    }

    public record ShopInfo(UUID id, String status, String shopName, long orders, long activeOrders) {
    }

    public record UserDetail(UserSummary user, boolean emailVerified, boolean hasPassword, boolean googleLinked,
                             Instant disabledAt, UUID disabledBy, String disabledReason,
                             Instant deletionRequestedAt, Instant deletedAt, long payments,
                             InfluencerInfo influencer, ShopInfo shop) {
    }

    public record DashboardView(long shopkeepers, long influencers, long disabledUsers, long newUsersLast7Days,
                                long pendingInfluencers, long pendingShops, long activeOrders,
                                long awaitingTravel, long disputedRequests, long videosWithIssue,
                                long pendingPayouts, long pendingPayoutPaise, long heldPayouts,
                                long failedRefunds, long disputedPayments, long newContacts,
                                long deletionRequests, long netRevenuePaise, long netRevenueThisMonthPaise) {
    }
}