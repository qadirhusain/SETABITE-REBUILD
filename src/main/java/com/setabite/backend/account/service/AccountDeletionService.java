package com.setabite.backend.account.service;

import com.setabite.backend.account.dto.AccountDtos.*;
import com.setabite.backend.audit.service.AuditService;
import com.setabite.backend.auth.enums.OtpPurpose;
import com.setabite.backend.auth.google.GoogleIdTokenService;
import com.setabite.backend.auth.service.LoginAttemptLimiter;
import com.setabite.backend.auth.service.OtpService;
import com.setabite.backend.auth.service.RefreshTokenService;
import com.setabite.backend.common.dto.MessageResponse;
import com.setabite.backend.common.exception.ApiException;
import com.setabite.backend.config.AppProperties;
import com.setabite.backend.contact.repository.ContactMessageRepository;
import com.setabite.backend.filestorage.FileStorage;
import com.setabite.backend.filestorage.StorageTx;
import com.setabite.backend.hiring.entity.PlanOrder;
import com.setabite.backend.hiring.enums.OrderStatus;
import com.setabite.backend.hiring.repository.HireRequestRepository;
import com.setabite.backend.hiring.repository.OrderServiceItemRepository;
import com.setabite.backend.hiring.repository.PlanOrderRepository;
import com.setabite.backend.hiring.service.HireRequestService;
import com.setabite.backend.hiring.service.HiringRules;
import com.setabite.backend.influencer.entity.InfluencerProfile;
import com.setabite.backend.influencer.enums.InfluencerStatus;
import com.setabite.backend.influencer.repository.InfluencerProfileRepository;
import com.setabite.backend.influencer.repository.InfluencerReelRepository;
import com.setabite.backend.mail.EmailService;
import com.setabite.backend.notification.enums.NotificationType;
import com.setabite.backend.notification.repository.NotificationRepository;
import com.setabite.backend.notification.service.AdminNotifier;
import com.setabite.backend.notification.service.NotificationService;
import com.setabite.backend.payment.enums.PayoutStatus;
import com.setabite.backend.payment.enums.RefundStatus;
import com.setabite.backend.payment.repository.PaymentRepository;
import com.setabite.backend.payment.repository.PayoutRepository;
import com.setabite.backend.payment.repository.RefundRepository;
import com.setabite.backend.security.UserStatusService;
import com.setabite.backend.shop.entity.ShopProfile;
import com.setabite.backend.shop.enums.ShopStatus;
import com.setabite.backend.shop.repository.ShopDocumentRepository;
import com.setabite.backend.shop.repository.ShopPhotoRepository;
import com.setabite.backend.shop.repository.ShopProfileRepository;
import com.setabite.backend.user.entity.User;
import com.setabite.backend.user.enums.Role;
import com.setabite.backend.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

/**
 * Account "delete" = personal data mitana, row nahi. Payments, invoices aur payouts ka record
 * (hisaab/GST) rehna zaroori hai aur woh users row se jude hain.
 */
@Service
@RequiredArgsConstructor
public class AccountDeletionService {

    private final UserRepository users;
    private final InfluencerProfileRepository influencers;
    private final InfluencerReelRepository reels;
    private final ShopProfileRepository shops;
    private final ShopDocumentRepository documents;
    private final ShopPhotoRepository photos;
    private final PlanOrderRepository orders;
    private final HireRequestRepository requests;
    private final OrderServiceItemRepository services;
    private final PaymentRepository payments;
    private final RefundRepository refunds;
    private final PayoutRepository payouts;
    private final ContactMessageRepository contacts;
    private final NotificationRepository notificationRows;
    private final NotificationService notifications;
    private final AdminNotifier adminNotifier;
    private final HireRequestService hireRequests;
    private final OtpService otpService;
    private final RefreshTokenService refreshTokenService;
    private final UserStatusService userStatusService;
    private final LoginAttemptLimiter loginAttemptLimiter;
    private final GoogleIdTokenService googleIdTokenService;
    private final PasswordEncoder passwordEncoder;
    private final FileStorage storage;
    private final EmailService emailService;
    private final AuditService audit;
    private final AppProperties props;

    @Transactional(readOnly = true)
    public DeletionStatus status(UUID userId) {
        return toStatus(find(userId));
    }

    @Transactional
    public DeletionStatus request(UUID userId, DeletionRequest body, String ipKey) {
        User user = lock(userId);
        requireNotAdmin(user);
        confirmIdentity(user, body, ipKey);
        if (user.getDeletionRequestedAt() != null) {
            return toStatus(user);                                  // dobara click: wahi status
        }
        user.setDeletionRequestedAt(Instant.now());

        if (user.getRole() == Role.INFLUENCER) {
            // profile lock: isi waqt aa rahi hire request intezaar karegi
            influencers.findByUserIdForUpdate(userId)
                    .ifPresent(p -> hireRequests.rejectPendingForLeavingInfluencer(p.getId()));
        } else {
            shops.findByUserIdForUpdate(userId).ifPresent(this::cancelUnpaidOrders);
        }
        notifications.notify(userId, NotificationType.ACCOUNT_DELETION_REQUESTED,
                "Account delete ki request mil gayi. " + graceDays() + " din baad, chalu kaam aur payment nipatne par, "
                        + "account delete hoga. Tab tak aap request wapas le sakte ho.",
                "/settings", "DELETION_REQ:" + userId + ":" + user.getDeletionRequestedAt().toEpochMilli(),
                "Account delete request");
        adminNotifier.notifyAdmins(NotificationType.ACCOUNT_DELETION_REQUESTED, "Ek user ne account delete maanga hai.",
                "/admin/users/" + userId,
                "DELETION_ADMIN:" + user.getDeletionRequestedAt().toEpochMilli(), null);
        return toStatus(user);
    }

    @Transactional
    public MessageResponse cancel(UUID userId) {
        User user = lock(userId);
        if (user.getDeletionRequestedAt() == null) {
            throw new ApiException(HttpStatus.CONFLICT, "NO_DELETION_REQUEST", "Delete request nahi hai");
        }
        user.setDeletionRequestedAt(null);
        return new MessageResponse("Delete request wapas le li gayi");
    }

    /** Job ke liye: grace period poora aur koi blocker nahi toh delete, warna chhod do (agli baar dekhenge). */
    @Transactional
    public boolean deleteIfDue(UUID userId) {
        User user = lock(userId);
        if (user.getDeletedAt() != null || user.getDeletionRequestedAt() == null || user.isDisabled()
                || user.getDeletionRequestedAt().plus(Duration.ofDays(graceDays())).isAfter(Instant.now())) {
            return false;
        }
        lockProfiles(user);
        if (!blockers(user).isEmpty()) {
            return false;
        }
        erase(user, null);
        return true;
    }

    /** Admin turant delete kar sakta hai (grace ke bina), par blockers yahan bhi lagu hain. */
    @Transactional
    public MessageResponse adminDelete(UUID adminId, UUID userId, String reason) {
        User user = lock(userId);
        requireNotAdmin(user);
        if (user.getDeletedAt() != null) {
            throw new ApiException(HttpStatus.CONFLICT, "ALREADY_DELETED", "Account pehle hi delete ho chuka hai");
        }
        if (user.isDisabled()) {
            throw new ApiException(HttpStatus.CONFLICT, "BANNED_USER_DELETE",
                    "Disabled user ko delete karne se wahi email dobara register ho sakti hai. Zaroori ho toh pehle enable karo");
        }
        lockProfiles(user);
        // lose hua dispute flag hamesha rehta hai, isliye admin use dekh kar aage badh sakta hai
        List<Blocker> blockers = blockers(user).stream().filter(b -> !b.code().equals("PAYMENT_DISPUTE")).toList();
        if (!blockers.isEmpty()) {
            throw new ApiException(HttpStatus.CONFLICT, "ACCOUNT_HAS_PENDING_WORK",
                    String.join("; ", blockers.stream().map(Blocker::message).toList()));
        }
        audit.log(adminId, "USER_DELETED", "USER", userId, "active", "deleted, reason=" + reason.strip());
        erase(user, adminId);
        return new MessageResponse("Account delete ho gaya");
    }

    // ===== blockers =====

    private List<Blocker> blockers(User user) {
        List<Blocker> list = new ArrayList<>();
        UUID userId = user.getId();
        if (user.getRole() == Role.SHOPKEEPER) {
            shops.findByUserId(userId).ifPresent(shop -> {
                if (!orders.findByShopIdAndStatusIn(shop.getId(), EnumSet.of(OrderStatus.ACTIVE)).isEmpty()) {
                    list.add(new Blocker("ACTIVE_PLAN",
                            "Aapka plan abhi active hai. Videos use karo ya support se plan band karwao"));
                }
                if (!requests.findIdsByShopAndStatuses(shop.getId(), HiringRules.OPEN).isEmpty()) {
                    list.add(new Blocker("OPEN_REQUESTS", "Kuch hire requests abhi chalu hain"));
                }
            });
        } else {
            influencers.findByUserId(userId).ifPresent(p -> {
                if (!requests.findByInfluencerIdAndStatusIn(p.getId(), HiringRules.OPEN).isEmpty()) {
                    list.add(new Blocker("OPEN_REQUESTS", "Kuch hire requests abhi chalu hain"));
                }
                if (payouts.existsByInfluencerIdAndStatusIn(p.getId(),
                        EnumSet.of(PayoutStatus.PENDING, PayoutStatus.ON_HOLD))) {
                    list.add(new Blocker("PENDING_PAYOUT", "Aapka payout abhi baaki hai"));
                }
            });
        }
        if (refunds.countUnsettledForUser(userId, EnumSet.of(RefundStatus.PENDING, RefundStatus.FAILED)) > 0) {
            list.add(new Blocker("PENDING_REFUND", "Ek refund abhi poora nahi hua"));
        }
        if (payments.existsByUserIdAndDisputedAtIsNotNull(userId)) {
            list.add(new Blocker("PAYMENT_DISPUTE", "Ek payment par bank dispute chal raha hai"));
        }
        return list;
    }

    // ===== erase =====

    private void erase(User user, UUID adminId) {
        UUID userId = user.getId();
        String email = user.getEmail();
        String name = user.getFullName();

        influencers.findByUserIdForUpdate(userId).ifPresent(this::eraseInfluencer);
        shops.findByUserIdForUpdate(userId).ifPresent(this::eraseShop);
        contacts.deleteByUser(userId);
        for (OtpPurpose purpose : OtpPurpose.values()) {
            otpService.discard(user, purpose);
        }
        notificationRows.deleteByUser(userId);

        Instant now = Instant.now();
        user.setFullName("Deleted user");
        user.setEmail("deleted+" + userId + "@deleted.invalid");   // asli email dobara signup ke liye free
        user.setPhone("0000000000");
        user.setPasswordHash(null);
        user.setGoogleSub(null);
        user.setCity("-");
        user.setState(null);
        user.setDisabledAt(now);                                    // purana token turant band
        user.setDisabledBy(adminId);
        user.setDisabledReason("ACCOUNT_DELETED");
        if (user.getDeletionRequestedAt() == null) {
            user.setDeletionRequestedAt(now);
        }
        user.setDeletedAt(now);
        userStatusService.evictAfterCommit(userId);

        afterCommit(() -> emailService.sendNotification(email, name, "Account delete ho gaya",
                "Aapka SETABITE account aur personal details delete kar diye gaye hain. Payment aur invoice ka "
                        + "record kanoon ke hisaab se rakha jaata hai."));
        // sabse last: bulk update persistence context clear karta hai
        refreshTokenService.revokeAllForUser(userId);
    }

    private void eraseInfluencer(InfluencerProfile p) {
        if (p.getPhotoKey() != null) {
            StorageTx.deleteAfterCommit(storage, p.getPhotoKey());
        }
        p.setPhotoKey(null);
        p.setPhotoContentType(null);
        p.setPhotoUpdatedAt(null);
        p.setState(null);
        p.setCity(null);
        p.setNiche(null);
        p.setLanguages(null);
        p.setBio(null);
        p.setFeePerVideoPaise(null);
        p.setUpiId(null);                          // purane payouts par jis UPI par paisa gaya woh record rehta hai
        p.setInstagramUsername(null);
        p.setVerifyCode(null);
        p.setVerifyCodeExpiresAt(null);
        p.setInstagramVerifiedAt(null);
        p.setFollowersCount(null);
        p.setReviewNote(null);
        p.setAdminPick(false);
        p.setRankScore(0);
        p.setStatus(InfluencerStatus.DRAFT);
        reels.deleteAll(reels.findByInfluencerIdOrderBySortOrderAscCreatedAtAsc(p.getId()));
    }

    private void eraseShop(ShopProfile p) {
        cancelUnpaidOrders(p);                     // admin delete mein request wala step chala hi nahi hota
        documents.findByShopIdOrderByCreatedAtAsc(p.getId()).forEach(d -> {
            StorageTx.deleteAfterCommit(storage, d.getFileKey());
            documents.delete(d);
        });
        photos.findByShopIdOrderBySortOrderAscCreatedAtAsc(p.getId()).forEach(x -> {
            StorageTx.deleteAfterCommit(storage, x.getFileKey());
            StorageTx.deleteAfterCommit(storage, x.getThumbKey());
            photos.delete(x);
        });
        for (PlanOrder o : orders.findByShopIdAndStatusIn(p.getId(), EnumSet.allOf(OrderStatus.class))) {
            services.findByOrderId(o.getId()).forEach(s -> {
                if (s.getLogoFileKey() != null) {
                    StorageTx.deleteAfterCommit(storage, s.getLogoFileKey());
                    s.setLogoFileKey(null);
                }
                s.setDetails(null);
            });
        }
        p.setShopName("Deleted shop");
        p.setOwnerName(null);
        p.setCategory(null);
        p.setAddress(null);
        p.setPincode(null);
        p.setGstin(null);                          // invoice par buyer details ki apni copy hai
        p.setGoogleMapsUrl(null);
        p.setReviewNote(null);
        p.setRankScore(0);
        p.setStatus(ShopStatus.DRAFT);
    }

    // ===== helpers =====

    private void cancelUnpaidOrders(ShopProfile shop) {
        for (PlanOrder o : orders.findByShopIdAndStatusIn(shop.getId(), EnumSet.of(OrderStatus.PENDING_PAYMENT))) {
            PlanOrder locked = orders.findByIdForUpdate(o.getId()).orElseThrow();
            if (locked.getStatus() == OrderStatus.PENDING_PAYMENT) {
                locked.setStatus(OrderStatus.CANCELLED);    // baad mein paisa aaya toh auto refund
            }
        }
    }

    private void lockProfiles(User user) {
        if (user.getRole() == Role.INFLUENCER) {
            influencers.findByUserIdForUpdate(user.getId());
        } else {
            shops.findByUserIdForUpdate(user.getId());
        }
    }

    private void confirmIdentity(User user, DeletionRequest body, String ipKey) {
        loginAttemptLimiter.assertAllowed(ipKey, user.getEmail());
        boolean ok = false;
        if (body.password() != null && !body.password().isEmpty()) {
            ok = user.getPasswordHash() != null
                    && body.password().getBytes(StandardCharsets.UTF_8).length <= 72
                    && passwordEncoder.matches(body.password(), user.getPasswordHash());
        } else if (body.googleIdToken() != null && !body.googleIdToken().isBlank()) {
            ok = user.getGoogleSub() != null
                    && googleIdTokenService.verify(body.googleIdToken()).sub().equals(user.getGoogleSub());
        } else {
            throw new ApiException(HttpStatus.BAD_REQUEST, "CONFIRMATION_REQUIRED",
                    "Confirm karne ke liye password (ya Google login) bhejo");
        }
        if (!ok) {
            loginAttemptLimiter.recordFailure(ipKey, user.getEmail());
            throw new ApiException(HttpStatus.BAD_REQUEST, "CONFIRMATION_FAILED", "Password ya Google account galat hai");
        }
        loginAttemptLimiter.reset(ipKey, user.getEmail());
    }

    private DeletionStatus toStatus(User user) {
        Instant at = user.getDeletionRequestedAt();
        return new DeletionStatus(at != null, at, at == null ? null : at.plus(Duration.ofDays(graceDays())),
                blockers(user));
    }

    private int graceDays() {
        return Math.max(0, props.getAccount().getDeletionGraceDays());
    }

    private void requireNotAdmin(User user) {
        if (user.getRole() == Role.ADMIN) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ADMIN_DELETE_NOT_ALLOWED", "Admin account delete nahi hota");
        }
    }

    private User find(UUID id) {
        return users.findById(id).orElseThrow(() ->
                new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "User nahi mila"));
    }

    private User lock(UUID id) {
        return users.findByIdForUpdate(id).orElseThrow(() ->
                new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "User nahi mila"));
    }

    private void afterCommit(Runnable task) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                task.run();
            }
        });
    }
}