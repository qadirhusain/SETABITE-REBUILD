package com.setabite.backend.influencer.service;

import com.setabite.backend.audit.service.AuditService;
import com.setabite.backend.common.dto.MessageResponse;
import com.setabite.backend.common.dto.PageResponse;
import com.setabite.backend.common.exception.ApiException;
import com.setabite.backend.filestorage.FileStorage;
import com.setabite.backend.filestorage.StorageTx;
import com.setabite.backend.influencer.dto.AdminInfluencerDtos.*;
import com.setabite.backend.influencer.dto.InfluencerDtos.ReelResponse;
import com.setabite.backend.influencer.dto.PhotoFile;
import com.setabite.backend.influencer.entity.InfluencerProfile;
import com.setabite.backend.influencer.entity.InfluencerReviewHistory;
import com.setabite.backend.influencer.enums.InfluencerStatus;
import com.setabite.backend.influencer.repository.InfluencerProfileRepository;
import com.setabite.backend.influencer.repository.InfluencerReelRepository;
import com.setabite.backend.influencer.repository.InfluencerReviewHistoryRepository;
import com.setabite.backend.notification.enums.NotificationType;
import com.setabite.backend.notification.service.NotificationService;
import com.setabite.backend.user.entity.User;
import com.setabite.backend.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AdminInfluencerService {

    private static final String LINK = "/dashboard/profile";

    private final InfluencerProfileRepository profiles;
    private final InfluencerReelRepository reels;
    private final InfluencerReviewHistoryRepository history;
    private final UserRepository userRepository;
    private final RankScoreService rankScoreService;
    private final FileStorage storage;
    private final NotificationService notifications;
    private final AuditService audit;
    private final ReelOwnership reelOwnership;

    @Transactional(readOnly = true)
    public PageResponse<Summary> list(InfluencerStatus status, int page, int size) {
        int safeSize = Math.clamp(size, 1, 100);
        // review queue mein sabse purani submission pehle
        Sort sort = status == InfluencerStatus.PENDING
                ? Sort.by("submittedAt").ascending()
                : Sort.by("updatedAt").descending();
        PageRequest pageable = PageRequest.of(Math.max(page, 0), safeSize, sort);
        Page<InfluencerProfile> result = status == null ? profiles.findAll(pageable)
                : profiles.findByStatus(status, pageable);

        Map<UUID, User> users = userRepository.findAllById(
                        result.getContent().stream().map(InfluencerProfile::getUserId).toList())
                .stream().collect(Collectors.toMap(User::getId, Function.identity()));
        return PageResponse.of(result, result.getContent().stream()
                .map(p -> summary(p, users.get(p.getUserId()))).toList());
    }

    @Transactional(readOnly = true)
    public Detail detail(UUID id) {
        InfluencerProfile p = find(id);
        User user = userRepository.findById(p.getUserId()).orElse(null);
        List<ReelResponse> reelList = reels.findByInfluencerIdOrderBySortOrderAscCreatedAtAsc(id).stream()
                .map(r -> new ReelResponse(r.getId(), r.getUrl(), r.getSortOrder())).toList();
        List<HistoryEntry> historyList = history.findByInfluencerIdOrderByCreatedAtDesc(id).stream()
                .map(h -> new HistoryEntry(h.getAdminId(), h.getFromStatus(), h.getToStatus(),
                        h.getNote(), h.getCreatedAt())).toList();
        return new Detail(summary(p, user), user == null ? null : user.getPhone(), p.getLanguages(), p.getBio(),
                p.getFeePerVideoPaise(), p.getUpiId(), p.getVerifyCode(), p.getVerifyCodeExpiresAt(),
                p.getInstagramVerifiedAt() != null, p.getReviewNote(), p.getPhotoKey() != null,
                reelList, historyList);
    }

    @Transactional(readOnly = true)
    public PhotoFile photo(UUID id) {
        InfluencerProfile p = find(id);
        if (p.getPhotoKey() == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "NO_PHOTO", "Photo nahi hai");
        }
        return new PhotoFile(storage.read(p.getPhotoKey()), p.getPhotoContentType());
    }

    @Transactional
    public MessageResponse deletePhoto(UUID adminId, UUID id) {
        InfluencerProfile p = find(id);
        if (p.getPhotoKey() == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "NO_PHOTO", "Photo nahi hai");
        }
        String oldKey = p.getPhotoKey();
        p.setPhotoKey(null);
        p.setPhotoContentType(null);
        p.setPhotoUpdatedAt(null);
        profiles.saveAndFlush(p);
        history.save(InfluencerReviewHistory.of(p.getId(), adminId, p.getStatus(), p.getStatus(),
                "Admin ne photo hata di"));
        audit.log(adminId, "INFLUENCER_PHOTO_REMOVED", "INFLUENCER", p.getId(), "photo=yes", "photo=no");
        notifications.notify(p.getUserId(), NotificationType.INFLUENCER_PHOTO_REMOVED,
                "Admin ne aapki profile photo hata di. Nayi, saaf photo upload karo.", LINK, null,
                "Profile photo hata di gayi");
        StorageTx.deleteAfterCommit(storage, oldKey);
        return new MessageResponse("Photo hata di gayi");
    }

    @Transactional
    public MessageResponse approve(UUID adminId, UUID id, ApproveRequest r) {
        InfluencerProfile p = find(id);
        checkVersion(p, r.version());
        requirePending(p);

        User user = userRepository.findById(p.getUserId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "User nahi mila"));
        if (user.isDisabled()) {
            throw new ApiException(HttpStatus.CONFLICT, "USER_DISABLED", "Disabled user ko approve nahi kar sakte");
        }
        if (p.getInstagramUsername() == null) {
            throw new ApiException(HttpStatus.CONFLICT, "INSTAGRAM_REQUIRED", "Instagram username nahi hai");
        }
        // naya handle hai toh DM code zaroori; sirf city badli ho toh purana verification chalega
        if (p.getInstagramVerifiedAt() == null && p.getVerifyCode() == null) {
            throw new ApiException(HttpStatus.CONFLICT, "INSTAGRAM_CODE_MISSING",
                    "Influencer ne abhi Instagram verification code generate nahi kiya");
        }
        if (profiles.existsByInstagramUsernameAndStatusAndIdNot(
                p.getInstagramUsername(), InfluencerStatus.VERIFIED, p.getId())) {
            throw instagramTaken();
        }

        reelOwnership.assertAllFree(p.getId());
        Instant now = Instant.now();
        p.setFollowersCount(r.followersCount());
        p.setFollowersCheckedAt(now);
        if (r.niche() != null && !r.niche().isBlank()) p.setNiche(r.niche().trim());
        if (p.getInstagramVerifiedAt() == null) p.setInstagramVerifiedAt(now);
        if (p.getFirstVerifiedAt() == null) p.setFirstVerifiedAt(now);    // freshness boost sirf pehli baar
        transition(p, adminId, InfluencerStatus.VERIFIED, null);
        p.setRankScore(rankScoreService.compute(p, rankScoreService.hiresLast90Days(p.getId()), now));

        try {
            profiles.saveAndFlush(p);
        } catch (DataIntegrityViolationException e) {       // do admin ek saath, same handle ke do profile approve karein
            throw instagramTaken();
        }
        audit.log(adminId, "INFLUENCER_APPROVED", "INFLUENCER", p.getId(), "status=PENDING",
                "status=VERIFIED, followers=" + r.followersCount());
        notifications.notify(p.getUserId(), NotificationType.INFLUENCER_VERIFIED,
                "Badhai ho! Aapki profile verify ho gayi aur ab shopkeepers ko dikh rahi hai.", LINK, null,
                "Profile verify ho gayi");
        return new MessageResponse("Influencer verify ho gaya");
    }

    @Transactional
    public MessageResponse requestChanges(UUID adminId, UUID id, DecisionRequest r) {
        InfluencerProfile p = decide(adminId, id, r, InfluencerStatus.CHANGES_REQUESTED);
        audit.log(adminId, "INFLUENCER_CHANGES_REQUESTED", "INFLUENCER", p.getId(), "status=PENDING",
                "status=CHANGES_REQUESTED, note=" + r.note().trim());
        notifications.notify(p.getUserId(), NotificationType.INFLUENCER_CHANGES_REQUESTED,
                "Aapki profile mein changes chahiye: " + r.note().trim(), LINK, null,
                "Profile mein changes chahiye");
        return new MessageResponse("Changes request bhej diya");
    }

    @Transactional
    public MessageResponse reject(UUID adminId, UUID id, DecisionRequest r) {
        InfluencerProfile p = decide(adminId, id, r, InfluencerStatus.REJECTED);
        audit.log(adminId, "INFLUENCER_REJECTED", "INFLUENCER", p.getId(), "status=PENDING",
                "status=REJECTED, note=" + r.note().trim());
        notifications.notify(p.getUserId(), NotificationType.INFLUENCER_REJECTED,
                "Aapki profile reject ho gayi: " + r.note().trim(), LINK, null, "Profile reject ho gayi");
        return new MessageResponse("Profile reject ho gayi");
    }

    @Transactional
    public MessageResponse patch(UUID adminId, UUID id, PatchRequest r) {
        InfluencerProfile p = find(id);
        checkVersion(p, r.version());
        Instant now = Instant.now();
        String before = "followers=" + p.getFollowersCount() + ", niche=" + p.getNiche()
                + ", pick=" + p.isAdminPick();

        if (r.adminPick() != null) {
            if (p.getStatus() != InfluencerStatus.VERIFIED) {
                throw new ApiException(HttpStatus.CONFLICT, "NOT_VERIFIED",
                        "SETABITE Pick sirf verified influencer ho sakta hai");
            }
            p.setAdminPick(r.adminPick());
        }
        if (r.followersCount() != null) {
            p.setFollowersCount(r.followersCount());
            p.setFollowersCheckedAt(now);
        }
        if (r.niche() != null && !r.niche().isBlank()) {
            p.setNiche(r.niche().trim());
        }
        if (p.getStatus() == InfluencerStatus.VERIFIED) {
            p.setRankScore(rankScoreService.compute(p, rankScoreService.hiresLast90Days(p.getId()), now));
        }
        profiles.saveAndFlush(p);
        audit.log(adminId, "INFLUENCER_PATCHED", "INFLUENCER", p.getId(), before,
                "followers=" + p.getFollowersCount() + ", niche=" + p.getNiche() + ", pick=" + p.isAdminPick());
        return new MessageResponse("Update ho gaya");
    }

    // ---------- helpers ----------

    private InfluencerProfile decide(UUID adminId, UUID id, DecisionRequest r, InfluencerStatus to) {
        InfluencerProfile p = find(id);
        checkVersion(p, r.version());
        requirePending(p);
        transition(p, adminId, to, r.note().trim());
        profiles.saveAndFlush(p);
        return p;
    }

    private void transition(InfluencerProfile p, UUID adminId, InfluencerStatus to, String note) {
        InfluencerStatus from = p.getStatus();
        p.setStatus(to);
        p.setReviewNote(note);
        p.setReviewedBy(adminId);
        p.setReviewedAt(Instant.now());
        history.save(InfluencerReviewHistory.of(p.getId(), adminId, from, to, note));
    }

    private void requirePending(InfluencerProfile p) {
        if (p.getStatus() != InfluencerStatus.PENDING) {
            throw new ApiException(HttpStatus.CONFLICT, "NOT_PENDING", "Sirf PENDING profile par yeh action ho sakta hai");
        }
    }

    private void checkVersion(InfluencerProfile p, Long version) {
        if (!p.getVersion().equals(version)) {
            throw new ApiException(HttpStatus.CONFLICT, "VERSION_CONFLICT",
                    "Yeh profile kisi aur ne abhi badal di. Page dobara kholo.");
        }
    }

    private ApiException instagramTaken() {
        return new ApiException(HttpStatus.CONFLICT, "INSTAGRAM_TAKEN",
                "Yeh Instagram handle kisi aur verified influencer ke paas hai");
    }

    private InfluencerProfile find(UUID id) {
        return profiles.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "INFLUENCER_NOT_FOUND", "Influencer nahi mila"));
    }

    private Summary summary(InfluencerProfile p, User user) {
        return new Summary(p.getId(), p.getUserId(), user == null ? null : user.getFullName(),
                user == null ? null : user.getEmail(), p.getStatus(), p.getState(), p.getCity(), p.getNiche(),
                p.getInstagramUsername(), p.getFollowersCount(), p.isAdminPick(), p.getRankScore(),
                p.getSubmittedAt(), p.getVersion());
    }
}