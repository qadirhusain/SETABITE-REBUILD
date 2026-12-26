package com.setabite.backend.influencer.service;

import com.setabite.backend.common.exception.ApiException;
import com.setabite.backend.common.util.ImageProcessor;
import com.setabite.backend.filestorage.FileStorage;
import com.setabite.backend.filestorage.StorageTx;
import com.setabite.backend.influencer.dto.InfluencerDtos.*;
import com.setabite.backend.influencer.dto.PhotoFile;
import com.setabite.backend.influencer.entity.InfluencerProfile;
import com.setabite.backend.influencer.entity.InfluencerReel;
import com.setabite.backend.influencer.entity.InfluencerReviewHistory;
import com.setabite.backend.influencer.enums.InfluencerStatus;
import com.setabite.backend.influencer.repository.InfluencerProfileRepository;
import com.setabite.backend.influencer.repository.InfluencerReelRepository;
import com.setabite.backend.influencer.repository.InfluencerReviewHistoryRepository;
import com.setabite.backend.location.entity.City;
import com.setabite.backend.location.service.CityService;
import com.setabite.backend.notification.enums.NotificationType;
import com.setabite.backend.notification.service.NotificationService;
import com.setabite.backend.user.entity.User;
import com.setabite.backend.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class InfluencerProfileService {

    public static final int MIN_REELS = 2;
    public static final int MAX_REELS = 6;
    private static final Duration CODE_VALIDITY = Duration.ofDays(7);
    private static final String CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";   // O/0, I/1 jaise confusing nahi
    private static final Pattern IG_USERNAME = Pattern.compile("^[a-z0-9._]{1,30}$");
    private static final Pattern REEL_URL = Pattern.compile(
            "^https?://(?:www\\.)?instagram\\.com/reel/([A-Za-z0-9_-]{5,30})/?(?:[?#].*)?$");

    private final SecureRandom random = new SecureRandom();

    private final InfluencerProfileRepository profiles;
    private final InfluencerReelRepository reels;
    private final InfluencerReviewHistoryRepository history;
    private final UserRepository userRepository;
    private final CityService cityService;
    private final FileStorage storage;
    private final ImageProcessor images;
    private final NotificationService notifications;
    private final ReelOwnership reelOwnership;

    // ---------- profile ----------

    @Transactional
    public ProfileResponse get(UUID userId) {
        return toResponse(load(userId, false));
    }

    @Transactional
    public ProfileResponse update(UUID userId, UpdateProfileRequest r) {
        InfluencerProfile p = load(userId, true);
        assertNotLocked(p);

        City city = cityService.requireActive(r.state(), r.city());
        String ig = normalizeInstagram(r.instagramUsername());

        boolean igChanged = !ig.equals(p.getInstagramUsername());
        boolean locationChanged = !city.getState().equals(p.getState()) || !city.getName().equals(p.getCity());

        p.setState(city.getState());
        p.setCity(city.getName());
        p.setNiche(r.niche().trim());
        p.setLanguages(r.languages().trim());
        p.setBio(r.bio().trim());
        p.setFeePerVideoPaise(r.feePerVideoPaise());

        if (igChanged) {
            // naya handle = naya verification: purana code aur verified mark dono khatam
            p.setInstagramUsername(ig);
            p.setVerifyCode(null);
            p.setVerifyCodeExpiresAt(null);
            p.setInstagramVerifiedAt(null);
        }

        // verified profile par handle ya city badli: wapas PENDING, listing se hide
        if (p.getStatus() == InfluencerStatus.VERIFIED && (igChanged || locationChanged)) {
            p.setStatus(InfluencerStatus.PENDING);
            p.setSubmittedAt(Instant.now());
            p.setReviewNote(null);
            history.save(InfluencerReviewHistory.of(p.getId(), null, InfluencerStatus.VERIFIED,
                    InfluencerStatus.PENDING, igChanged ? "Instagram handle badla" : "City badli"));
            notifications.notify(userId, NotificationType.INFLUENCER_BACK_TO_REVIEW,
                    "Aapne " + (igChanged ? "Instagram handle" : "city") + " badla, isliye profile dobara review mein gayi "
                            + "aur abhi listing se hidden hai.", "/dashboard/profile", null, null);
        }
        profiles.saveAndFlush(p);
        return toResponse(p);
    }

    @Transactional
    public ProfileResponse updatePayoutDetails(UUID userId, PayoutDetailsRequest r) {
        InfluencerProfile p = load(userId, true);
        p.setUpiId(r.upiId().trim());
        profiles.saveAndFlush(p);
        return toResponse(p);
    }

    // ---------- reels ----------

    @Transactional
    public ProfileResponse addReel(UUID userId, ReelRequest r) {
        InfluencerProfile p = load(userId, true);        // row lock: limit paar nahi hogi
        assertNotLocked(p);
        String url = normalizeReel(r.url());

        if (reels.countByInfluencerId(p.getId()) >= MAX_REELS) {
            throw new ApiException(HttpStatus.CONFLICT, "REEL_LIMIT", "Max " + MAX_REELS + " reels hi jod sakte ho");
        }
        if (reels.existsByInfluencerIdAndUrl(p.getId(), url)) {
            throw new ApiException(HttpStatus.CONFLICT, "REEL_EXISTS", "Yeh reel pehle se jodi hui hai");
        }
        reelOwnership.assertFree(url, p.getId());
        InfluencerReel reel = new InfluencerReel();
        reel.setInfluencerId(p.getId());
        reel.setUrl(url);
        reel.setSortOrder(reels.maxSortOrder(p.getId()) + 1);
        reels.saveAndFlush(reel);
        return toResponse(p);
    }

    @Transactional
    public ProfileResponse deleteReel(UUID userId, UUID reelId) {
        InfluencerProfile p = load(userId, true);
        assertNotLocked(p);
        InfluencerReel reel = reels.findByIdAndInfluencerId(reelId, p.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "REEL_NOT_FOUND", "Reel nahi mili"));
        if (p.getStatus() == InfluencerStatus.VERIFIED && reels.countByInfluencerId(p.getId()) <= MIN_REELS) {
            throw new ApiException(HttpStatus.CONFLICT, "MIN_REELS",
                    "Kam se kam " + MIN_REELS + " reels rehni chahiye. Pehle nayi reel jodo.");
        }
        reels.delete(reel);
        reels.flush();
        return toResponse(p);
    }

    // ---------- Instagram DM code ----------

    @Transactional
    public InstagramCodeResponse instagramCode(UUID userId) {
        InfluencerProfile p = load(userId, true);
        if (p.getInstagramUsername() == null) {
            throw new ApiException(HttpStatus.CONFLICT, "INSTAGRAM_REQUIRED",
                    "Pehle profile mein Instagram username save karo");
        }
        Instant now = Instant.now();
        // abhi ka code chalu hai toh wahi do: baar-baar naya banane se DM mismatch hota hai
        boolean valid = p.getVerifyCode() != null && p.getVerifyCodeExpiresAt() != null
                && p.getVerifyCodeExpiresAt().isAfter(now);
        if (!valid) {
            p.setVerifyCode("SB-" + randomCode(6));
            p.setVerifyCodeExpiresAt(now.plus(CODE_VALIDITY));
            profiles.saveAndFlush(p);
        }
        return new InstagramCodeResponse(p.getVerifyCode(), p.getVerifyCodeExpiresAt(), p.getInstagramUsername());
    }

    // ---------- submit / withdraw ----------

    @Transactional
    public ProfileResponse submit(UUID userId) {
        InfluencerProfile p = load(userId, true);
        if (p.getStatus() == InfluencerStatus.PENDING) {
            throw new ApiException(HttpStatus.CONFLICT, "ALREADY_PENDING", "Profile review mein hai");
        }
        if (p.getStatus() == InfluencerStatus.VERIFIED) {
            throw new ApiException(HttpStatus.CONFLICT, "ALREADY_VERIFIED", "Profile pehle se verified hai");
        }
        List<String> missing = missingForSubmit(p);
        if (!missing.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PROFILE_INCOMPLETE",
                    "Submit se pehle yeh poora karo: " + String.join(", ", missing));
        }
        reelOwnership.assertAllFree(p.getId());
        InfluencerStatus from = p.getStatus();
        p.setStatus(InfluencerStatus.PENDING);
        p.setSubmittedAt(Instant.now());
        p.setReviewNote(null);
        history.save(InfluencerReviewHistory.of(p.getId(), null, from, InfluencerStatus.PENDING, null));
        profiles.saveAndFlush(p);
        return toResponse(p);
    }

    /** Review ke dauran edit lock hai. Badalna ho toh pehle submission wapas lo. */
    @Transactional
    public ProfileResponse withdraw(UUID userId) {
        InfluencerProfile p = load(userId, true);
        if (p.getStatus() != InfluencerStatus.PENDING) {
            throw new ApiException(HttpStatus.CONFLICT, "NOT_PENDING", "Profile review mein nahi hai");
        }
        p.setStatus(InfluencerStatus.DRAFT);
        history.save(InfluencerReviewHistory.of(p.getId(), null, InfluencerStatus.PENDING,
                InfluencerStatus.DRAFT, "Influencer ne submission wapas li"));
        profiles.saveAndFlush(p);
        return toResponse(p);
    }

    // ---------- helpers ----------

    List<String> missingForSubmit(InfluencerProfile p) {
        List<String> missing = new ArrayList<>();
        if (blank(p.getState()) || blank(p.getCity())) missing.add("state aur city");
        if (blank(p.getNiche())) missing.add("niche");
        if (blank(p.getLanguages())) missing.add("languages");
        if (blank(p.getBio())) missing.add("bio");
        if (p.getFeePerVideoPaise() == null) missing.add("fee per video");
        if (blank(p.getInstagramUsername())) missing.add("Instagram username");
        boolean codeOk = p.getVerifyCode() != null && p.getVerifyCodeExpiresAt() != null
                && p.getVerifyCodeExpiresAt().isAfter(Instant.now());
        if (!codeOk) missing.add("Instagram verification code (DM) chalu hona chahiye");
        long reelCount = reels.countByInfluencerId(p.getId());
        if (reelCount < MIN_REELS) missing.add("kam se kam " + MIN_REELS + " reels");
        return missing;
    }

    /** Profile row (lazy): pehli baar users ke state/city se banti hai. */
    private InfluencerProfile load(UUID userId, boolean lock) {
        var existing = lock ? profiles.findByUserIdForUpdate(userId) : profiles.findByUserId(userId);
        if (existing.isPresent()) {
            return existing.get();
        }
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "User nahi mila"));
        profiles.insertIfAbsent(UUID.randomUUID(), userId, user.getState(), user.getCity());
        return (lock ? profiles.findByUserIdForUpdate(userId) : profiles.findByUserId(userId))
                .orElseThrow(() -> new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "PROFILE_ERROR",
                        "Profile nahi ban payi, dobara try karo"));
    }

    private void assertNotLocked(InfluencerProfile p) {
        if (p.getStatus() == InfluencerStatus.PENDING) {
            throw new ApiException(HttpStatus.CONFLICT, "PROFILE_LOCKED",
                    "Review ke dauran profile edit nahi ho sakti. Badalna ho toh pehle submission wapas lo.");
        }
    }

    private String normalizeInstagram(String raw) {
        String u = raw.trim().toLowerCase(Locale.ROOT);
        if (u.startsWith("@")) u = u.substring(1);
        if (!IG_USERNAME.matcher(u).matches()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_INSTAGRAM",
                    "Instagram username galat hai (sirf letters, numbers, . aur _)");
        }
        return u;
    }

    private String normalizeReel(String raw) {
        Matcher m = REEL_URL.matcher(raw.trim());
        if (!m.matches()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_REEL_URL",
                    "Sirf Instagram reel ka link do (instagram.com/reel/...)");
        }
        return "https://www.instagram.com/reel/" + m.group(1) + "/";    // query/tracking hata ke ek jaisa format
    }

    private String randomCode(int length) {
        StringBuilder sb = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            sb.append(CODE_CHARS.charAt(random.nextInt(CODE_CHARS.length())));
        }
        return sb.toString();
    }

    private boolean blank(String s) {
        return s == null || s.isBlank();
    }

    private ProfileResponse toResponse(InfluencerProfile p) {
        List<ReelResponse> reelList = reels.findByInfluencerIdOrderBySortOrderAscCreatedAtAsc(p.getId()).stream()
                .map(r -> new ReelResponse(r.getId(), r.getUrl(), r.getSortOrder())).toList();
        boolean editable = p.getStatus() == InfluencerStatus.DRAFT
                || p.getStatus() == InfluencerStatus.CHANGES_REQUESTED
                || p.getStatus() == InfluencerStatus.REJECTED;
        return new ProfileResponse(p.getId(), p.getStatus(), p.getState(), p.getCity(), p.getNiche(),
                p.getLanguages(), p.getBio(), p.getFeePerVideoPaise(), p.getUpiId(), p.getInstagramUsername(),
                p.getInstagramVerifiedAt() != null, p.getVerifyCode(), p.getVerifyCodeExpiresAt(),
                p.getFollowersCount(), p.getReviewNote(), p.getSubmittedAt(), p.getReviewedAt(),
                p.getRankScore(), p.getPhotoKey() != null, p.getVersion(), reelList,
                editable ? missingForSubmit(p) : List.of());
    }

    @Transactional
    public ProfileResponse uploadPhoto(UUID userId, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "FILE_REQUIRED", "Photo file chuno");
        }
        InfluencerProfile p = load(userId, true);
        assertNotLocked(p);

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "UPLOAD_FAILED", "Upload poora nahi hua, dobara try karo");
        }
        ImageProcessor.Processed img = images.profilePhoto(bytes);

        String oldKey = p.getPhotoKey();
        String newKey = "influencers/" + userId + "/photo-" + UUID.randomUUID() + ".jpg";
        storage.save(newKey, img.data());
        StorageTx.deleteOnRollback(storage, newKey);                 // DB fail ho toh nayi file bhi hat jaye

        p.setPhotoKey(newKey);
        p.setPhotoContentType(img.contentType());
        p.setPhotoUpdatedAt(Instant.now());
        profiles.saveAndFlush(p);
        if (oldKey != null) {
            StorageTx.deleteAfterCommit(storage, oldKey);            // purani file commit ke baad hi hatti hai
        }
        return toResponse(p);
    }

    @Transactional
    public ProfileResponse deletePhoto(UUID userId) {
        InfluencerProfile p = load(userId, true);
        assertNotLocked(p);
        if (p.getPhotoKey() == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "NO_PHOTO", "Photo nahi hai");
        }
        String oldKey = p.getPhotoKey();
        p.setPhotoKey(null);
        p.setPhotoContentType(null);
        p.setPhotoUpdatedAt(null);
        profiles.saveAndFlush(p);
        StorageTx.deleteAfterCommit(storage, oldKey);
        return toResponse(p);
    }

    @Transactional(readOnly = true)
    public PhotoFile ownPhoto(UUID userId) {
        InfluencerProfile p = profiles.findByUserId(userId)
                .filter(x -> x.getPhotoKey() != null)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NO_PHOTO", "Photo nahi hai"));
        return new PhotoFile(storage.read(p.getPhotoKey()), p.getPhotoContentType());
    }
}