package com.setabite.backend.shop.service;

import com.setabite.backend.common.exception.ApiException;
import com.setabite.backend.notification.enums.NotificationType;
import com.setabite.backend.notification.service.NotificationService;
import com.setabite.backend.shop.entity.ShopProfile;
import com.setabite.backend.shop.entity.ShopReviewHistory;
import com.setabite.backend.shop.enums.ShopStatus;
import com.setabite.backend.shop.repository.ShopProfileRepository;
import com.setabite.backend.shop.repository.ShopReviewHistoryRepository;
import com.setabite.backend.user.entity.User;
import com.setabite.backend.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.UUID;

@Component
@RequiredArgsConstructor
class ShopLifecycle {

    static final String LINK = "/dashboard/verification";

    private final ShopProfileRepository profiles;
    private final ShopReviewHistoryRepository history;
    private final UserRepository userRepository;
    private final NotificationService notifications;

    ShopProfile load(UUID userId, boolean lock) {
        var existing = lock ? profiles.findByUserIdForUpdate(userId) : profiles.findByUserId(userId);
        if (existing.isPresent()) {
            return existing.get();
        }
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "User nahi mila"));
        profiles.insertIfAbsent(UUID.randomUUID(), userId, user.getState(), user.getCity());
        return (lock ? profiles.findByUserIdForUpdate(userId) : profiles.findByUserId(userId))
                .orElseThrow(() -> new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "PROFILE_ERROR",
                        "Shop profile nahi ban payi, dobara try karo"));
    }

    void assertNotLocked(ShopProfile p) {
        if (p.getStatus() == ShopStatus.PENDING) {
            throw new ApiException(HttpStatus.CONFLICT, "PROFILE_LOCKED",
                    "Review ke dauran shop profile edit nahi ho sakti. Badalna ho toh pehle submission wapas lo.");
        }
    }

    boolean backToReview(ShopProfile p, String reason) {
        if (p.getStatus() != ShopStatus.VERIFIED) {
            return false;
        }
        p.setStatus(ShopStatus.PENDING);
        p.setSubmittedAt(Instant.now());
        p.setReviewNote(null);
        history.save(ShopReviewHistory.of(p.getId(), null, ShopStatus.VERIFIED, ShopStatus.PENDING, reason));
        notifications.notify(p.getUserId(), NotificationType.SHOP_BACK_TO_REVIEW,
                "Aapne shop ki zaroori detail badli (" + reason + "), isliye shop dobara review mein gayi hai. "
                        + "Verify hone tak nayi plan kharid band rahegi; chalu orders chalte rahenge.",
                LINK, null, null);
        return true;
    }
}