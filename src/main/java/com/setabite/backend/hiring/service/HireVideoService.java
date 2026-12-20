package com.setabite.backend.hiring.service;

import com.setabite.backend.audit.service.AuditService;
import com.setabite.backend.common.dto.PageResponse;
import com.setabite.backend.common.exception.ApiException;
import com.setabite.backend.hiring.dto.HiringDtos.*;
import com.setabite.backend.hiring.entity.HireRequest;
import com.setabite.backend.hiring.entity.HireVideo;
import com.setabite.backend.hiring.entity.PlanOrder;
import com.setabite.backend.hiring.enums.HireStatus;
import com.setabite.backend.hiring.enums.VideoStatus;
import com.setabite.backend.hiring.enums.WorkStatus;
import com.setabite.backend.hiring.repository.HireRequestRepository;
import com.setabite.backend.hiring.repository.HireVideoRepository;
import com.setabite.backend.hiring.repository.PlanOrderRepository;
import com.setabite.backend.hiring.service.HiringParties.Parties;
import com.setabite.backend.influencer.repository.InfluencerProfileRepository;
import com.setabite.backend.notification.enums.NotificationType;
import com.setabite.backend.notification.service.NotificationService;
import com.setabite.backend.shop.entity.ShopProfile;
import com.setabite.backend.shop.repository.ShopProfileRepository;
import com.setabite.backend.user.enums.Role;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;

/**
 * Video flow: SHOOT_PENDING -> EDITING -> REVIEW -> APPROVED -> POSTED (problem: REVIEW -> ISSUE -> REVIEW).
 * Shoot done, links, review ke liye bhejo: admin aur influencer. Approve, problem, post: sirf shopkeeper.
 * Lock ka kram: pehle request, phir video.
 */
@Service
@RequiredArgsConstructor
public class HireVideoService {

    private static final Set<HireStatus> ACTIVE_ONLY = EnumSet.of(HireStatus.ACCEPTED);
    private static final Set<HireStatus> ACTIVE_OR_DONE = EnumSet.of(HireStatus.ACCEPTED, HireStatus.COMPLETED);
    private static final Set<VideoStatus> NOT_YET_APPROVED = EnumSet.of(VideoStatus.SHOOT_PENDING,
            VideoStatus.EDITING, VideoStatus.REVIEW, VideoStatus.ISSUE);

    private final HireVideoRepository videos;
    private final HireRequestRepository requests;
    private final PlanOrderRepository orders;
    private final ShopProfileRepository shops;
    private final InfluencerProfileRepository influencers;
    private final HiringMapper mapper;
    private final HiringParties partiesLookup;
    private final HireRequestService hireRequests;
    private final OrderLifecycleService lifecycle;
    private final NotificationService notifications;
    private final AuditService audit;

    private record Ctx(HireVideo video, HireRequest request) {
    }

    // ===== influencer / admin =====

    @Transactional
    public VideoView setLinks(UUID userId, Role role, UUID videoId, VideoLinksRequest req) {
        Ctx c = load(userId, role, videoId, ACTIVE_ONLY);
        HireVideo v = c.video();
        if (v.getStatus() != VideoStatus.SHOOT_PENDING && v.getStatus() != VideoStatus.EDITING
                && v.getStatus() != VideoStatus.ISSUE) {
            throw invalidVideoState("Is stage par link badla nahi ja sakta");
        }
        String raw = HiringRules.driveUrl(req.rawUrl(), "Raw footage ka link");
        String preview = HiringRules.driveUrl(req.previewUrl(), "Preview ka link");
        if (raw == null && preview == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "LINK_REQUIRED", "Kam se kam ek link do");
        }
        if (raw != null) {
            v.setRawUrl(raw);
        }
        if (preview != null) {
            v.setPreviewUrl(preview);
        }
        return mapper.videoView(v);
    }

    /** SHOOT_PENDING -> EDITING. Raw footage ka Drive link zaroori. */
    @Transactional
    public VideoView shootDone(UUID userId, Role role, UUID videoId, ShootDoneRequest req) {
        Ctx c = load(userId, role, videoId, ACTIVE_ONLY);
        HireVideo v = c.video();
        requireStatus(v, VideoStatus.SHOOT_PENDING, "Shoot pehle hi ho chuka hai");
        String raw = HiringRules.driveUrl(req == null ? null : req.rawUrl(), "Raw footage ka link");
        if (raw != null) {
            v.setRawUrl(raw);
        }
        if (v.getRawUrl() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "RAW_LINK_REQUIRED",
                    "Shoot done karne se pehle raw footage ka Drive link do");
        }
        changed(v, VideoStatus.EDITING, userId);
        return mapper.videoView(v);
    }

    /** EDITING / ISSUE -> REVIEW. Preview link zaroori; shopkeeper ke paas 3 din, phir auto approve. */
    @Transactional
    public VideoView sendForReview(UUID userId, Role role, UUID videoId) {
        Ctx c = load(userId, role, videoId, ACTIVE_ONLY);
        HireVideo v = c.video();
        if (v.getStatus() != VideoStatus.EDITING && v.getStatus() != VideoStatus.ISSUE) {
            throw invalidVideoState("Review ke liye sirf editing wali ya problem wali video bheji ja sakti hai");
        }
        if (v.getPreviewUrl() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PREVIEW_LINK_REQUIRED",
                    "Review ke liye edit ki hui video ka Drive link do");
        }
        Instant now = Instant.now();
        changed(v, VideoStatus.REVIEW, userId);
        v.setReadyAt(now);
        v.setApproveBy(now.plus(HiringRules.REVIEW_WINDOW));
        v.setIssueNote(null);

        Parties p = partiesLookup.of(c.request());
        notifications.notify(p.shopUserId(), NotificationType.VIDEO_IN_REVIEW,
                "Aapki video review ke liye ready hai. 3 din ke andar approve karo ya problem batao, "
                        + "warna video apne aap approve ho jayegi.",
                "/shop/hire-requests/" + c.request().getId(),
                "VIDEO_REVIEW:" + v.getId() + ":" + now.toEpochMilli(), "Video review ke liye ready");
        return mapper.videoView(v);
    }

    // ===== shopkeeper =====

    @Transactional
    public VideoView approve(UUID userId, UUID videoId) {
        Ctx c = load(userId, Role.SHOPKEEPER, videoId, ACTIVE_ONLY);
        requireStatus(c.video(), VideoStatus.REVIEW, "Sirf review wali video approve ho sakti hai");
        approveVideo(c, userId);
        return mapper.videoView(c.video());
    }

    /** V1 mein koi revision nahi: sirf asli problem. */
    @Transactional
    public VideoView reportProblem(UUID userId, UUID videoId, String note) {
        Ctx c = load(userId, Role.SHOPKEEPER, videoId, ACTIVE_ONLY);
        HireVideo v = c.video();
        requireStatus(v, VideoStatus.REVIEW, "Sirf review wali video par problem bataya ja sakta hai");
        changed(v, VideoStatus.ISSUE, userId);
        v.setIssueNote(note.trim());
        v.setApproveBy(null);
        Parties p = partiesLookup.of(c.request());
        notifications.notify(p.influencerUserId(), NotificationType.VIDEO_ISSUE,
                "Shopkeeper ne video mein problem bataya: " + v.getIssueNote(),
                "/influencer/requests/" + c.request().getId(),
                "VIDEO_ISSUE:" + v.getId() + ":" + Instant.now().toEpochMilli(), "Video mein problem");
        return mapper.videoView(v);
    }

    /** Shopkeeper apne Instagram handle se post karke reel ka link yahan likhta hai. */
    @Transactional
    public VideoView markPosted(UUID userId, UUID videoId, String reelUrl) {
        Ctx c = load(userId, Role.SHOPKEEPER, videoId, ACTIVE_OR_DONE);
        HireVideo v = c.video();
        requireStatus(v, VideoStatus.APPROVED, "Post karne se pehle video approve honi chahiye");
        v.setReelUrl(HiringRules.reelUrl(reelUrl));
        v.setPostedAt(Instant.now());
        changed(v, VideoStatus.POSTED, userId);
        return mapper.videoView(v);
    }

    // ===== admin =====

    @Transactional
    public VideoView adminAds(UUID adminId, UUID videoId, AdsPatchRequest req) {
        Ctx c = load(adminId, Role.ADMIN, videoId, ACTIVE_OR_DONE);
        HireVideo v = c.video();
        if (req.adsStatus() == null && req.viewsDelivered() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "NOTHING_TO_UPDATE", "Kuch badalne ko nahi diya");
        }
        String old = v.getAdsStatus() + "|" + v.getViewsDelivered();
        if (req.adsStatus() != null) {
            if (req.adsStatus() != WorkStatus.PENDING && v.getStatus() != VideoStatus.APPROVED
                    && v.getStatus() != VideoStatus.POSTED) {
                throw new ApiException(HttpStatus.CONFLICT, "ADS_NOT_READY",
                        "Ads tabhi shuru ho sakte hain jab video approve ho chuki ho");
            }
            v.setAdsStatus(req.adsStatus());
        }
        if (req.viewsDelivered() != null) {
            v.setViewsDelivered(req.viewsDelivered());
        }
        audit.log(adminId, "VIDEO_ADS_UPDATED", "HIRE_VIDEO", v.getId(), old,
                v.getAdsStatus() + "|" + v.getViewsDelivered());
        if (c.request().getStatus() == HireStatus.COMPLETED) {
            videos.flush();
            lifecycle.recheckCompletion(c.request().getOrderId());
        }
        return mapper.videoView(v);
    }

    @Transactional(readOnly = true)
    public PageResponse<VideoView> adminList(VideoStatus status, int page, int size) {
        PageRequest p = PageRequest.of(Math.max(page, 0), Math.clamp(size, 1, 100), Sort.by("updatedAt").descending());
        Page<HireVideo> result = status == null ? videos.findAll(p) : videos.findByStatus(status, p);
        return PageResponse.of(result, result.getContent().stream().map(mapper::videoView).toList());
    }

    // ===== system (job) =====

    @Transactional
    public void autoApprove(UUID videoId) {
        HireVideo probe = videos.findById(videoId).orElse(null);
        if (probe == null) {
            return;
        }
        HireRequest r = requests.findByIdForUpdate(probe.getHireRequestId()).orElse(null);
        if (r == null || r.getStatus() != HireStatus.ACCEPTED) {
            return;
        }
        HireVideo v = videos.findByIdForUpdate(videoId).orElse(null);
        if (v == null || v.getStatus() != VideoStatus.REVIEW || v.getApproveBy() == null
                || v.getApproveBy().isAfter(Instant.now())) {
            return;
        }
        approveVideo(new Ctx(v, r), null);
        Parties p = partiesLookup.of(r);
        notifications.notify(p.shopUserId(), NotificationType.VIDEO_APPROVED,
                "3 din mein jawab na aane se ek video apne aap approve ho gayi.",
                "/shop/hire-requests/" + r.getId(), "VIDEO_AUTO:" + v.getId(), "Video auto approve hui");
        notifications.notify(p.influencerUserId(), NotificationType.VIDEO_APPROVED,
                "Aapki ek video approve ho gayi.",
                "/influencer/requests/" + r.getId(), "VIDEO_AUTO_INF:" + v.getId(), null);
    }

    // ===== internal =====

    private void approveVideo(Ctx c, UUID by) {
        HireVideo v = c.video();
        changed(v, VideoStatus.APPROVED, by);
        v.setApprovedAt(Instant.now());
        v.setApproveBy(null);
        videos.flush();
        completeIfAllApproved(c.request());
    }

    void completeIfAllApproved(HireRequest r) {
        if (r.getStatus() == HireStatus.ACCEPTED
                && videos.countByHireRequestIdAndStatusIn(r.getId(), NOT_YET_APPROVED) == 0) {
            hireRequests.complete(r);
        }
    }

    private Ctx load(UUID userId, Role role, UUID videoId, Set<HireStatus> allowedRequestStatuses) {
        HireVideo probe = videos.findById(videoId).orElseThrow(this::notFound);
        HireRequest r = requests.findByIdForUpdate(probe.getHireRequestId()).orElseThrow(this::notFound);
        HireVideo v = videos.findByIdForUpdate(videoId).orElseThrow(this::notFound);
        authorize(userId, role, r);
        if (!allowedRequestStatuses.contains(r.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "REQUEST_NOT_ACTIVE",
                    "Is request par abhi ye kaam nahi ho sakta (status " + r.getStatus() + ")");
        }
        return new Ctx(v, r);
    }

    private void authorize(UUID userId, Role role, HireRequest r) {
        switch (role) {
            case ADMIN -> {
            }
            case INFLUENCER -> influencers.findByUserId(userId)
                    .filter(i -> i.getId().equals(r.getInfluencerId()))
                    .orElseThrow(this::notFound);
            case SHOPKEEPER -> {
                ShopProfile shop = shops.findByUserId(userId).orElseThrow(this::notFound);
                PlanOrder o = orders.findById(r.getOrderId()).orElseThrow(this::notFound);
                if (!o.getShopId().equals(shop.getId())) {
                    throw notFound();
                }
            }
        }
    }

    private void changed(HireVideo v, VideoStatus status, UUID by) {
        v.setStatus(status);
        v.setStatusChangedBy(by);
        v.setStatusChangedAt(Instant.now());
    }

    private void requireStatus(HireVideo v, VideoStatus expected, String message) {
        if (v.getStatus() != expected) {
            throw invalidVideoState(message);
        }
    }

    private ApiException invalidVideoState(String message) {
        return new ApiException(HttpStatus.CONFLICT, "INVALID_VIDEO_STATE", message);
    }

    private ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "VIDEO_NOT_FOUND", "Video nahi mili");
    }
}