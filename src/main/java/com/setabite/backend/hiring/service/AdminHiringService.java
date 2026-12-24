package com.setabite.backend.hiring.service;

import com.setabite.backend.audit.service.AuditService;
import com.setabite.backend.common.dto.PageResponse;
import com.setabite.backend.common.exception.ApiException;
import com.setabite.backend.hiring.dto.HiringDtos.*;
import com.setabite.backend.hiring.entity.HireRequest;
import com.setabite.backend.hiring.entity.HireVideo;
import com.setabite.backend.hiring.entity.PlanOrder;
import com.setabite.backend.hiring.enums.HireStatus;
import com.setabite.backend.hiring.enums.OrderStatus;
import com.setabite.backend.hiring.enums.VideoStatus;
import com.setabite.backend.hiring.repository.HireRequestRepository;
import com.setabite.backend.hiring.repository.HireVideoRepository;
import com.setabite.backend.hiring.service.HiringParties.Parties;
import com.setabite.backend.influencer.entity.InfluencerProfile;
import com.setabite.backend.influencer.repository.InfluencerProfileRepository;
import com.setabite.backend.notification.enums.NotificationType;
import com.setabite.backend.notification.service.NotificationService;
import com.setabite.backend.shop.entity.ShopProfile;
import com.setabite.backend.shop.repository.ShopProfileRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AdminHiringService {

    private final HireRequestRepository requests;
    private final HireVideoRepository videos;
    private final ShopProfileRepository shops;
    private final InfluencerProfileRepository influencers;
    private final HireRequestService hireRequests;
    private final HireVideoService hireVideos;
    private final OrderLifecycleService lifecycle;
    private final HiringMapper mapper;
    private final HiringParties partiesLookup;
    private final NotificationService notifications;
    private final AuditService audit;

    @Transactional(readOnly = true)
    public PageResponse<HireRequestView> list(HireStatus status, boolean awaitingTravel, int page, int size) {
        PageRequest p = PageRequest.of(Math.max(page, 0), Math.clamp(size, 1, 100), Sort.by("createdAt").descending());
        Page<HireRequest> result;
        if (awaitingTravel) {
            result = requests.findByStatusAndOtherCityTrueAndTravelPaiseIsNull(HireStatus.AWAITING_PAYMENT, p);
        } else if (status != null) {
            result = requests.findByStatus(status, p);
        } else {
            result = requests.findAll(p);
        }
        return PageResponse.of(result, mapper.requestViews(result.getContent(), false));
    }

    @Transactional(readOnly = true)
    public HireRequestView detail(UUID requestId) {
        HireRequest r = requests.findById(requestId).orElseThrow(this::notFound);
        return mapper.requestView(r, true);
    }

    /** Doosri city: accept ke baad admin travel kharcha (GST se pehle) daalta hai; tab 24h payment time shuru. */
    @Transactional
    public HireRequestView setTravel(UUID adminId, UUID requestId, long travelPaise) {
        HireRequest r = lock(requestId);
        if (r.getStatus() != HireStatus.AWAITING_PAYMENT || !r.isOtherCity()) {
            throw new ApiException(HttpStatus.CONFLICT, "TRAVEL_NOT_APPLICABLE",
                    "Travel kharcha sirf accept ho chuki doosri-city request par daala jaata hai");
        }
        if (r.getTravelPaise() != null) {
            throw new ApiException(HttpStatus.CONFLICT, "TRAVEL_ALREADY_SET", "Travel kharcha pehle se tay hai");
        }
        r.setTravelPaise(travelPaise);
        audit.log(adminId, "HIRE_TRAVEL_SET", "HIRE_REQUEST", r.getId(), "null", String.valueOf(travelPaise));

        Parties p = partiesLookup.of(r);
        Long base = HiringRules.extraBase(r);
        if (base == null || base == 0L) {
            hireRequests.startShoot(r);
        } else {
            r.setPayBy(Instant.now().plus(HiringRules.PAY_WINDOW));
            notifications.notify(p.shopUserId(), NotificationType.TRAVEL_CHARGE_SET,
                    "Doosri city ka travel kharcha tay ho gaya.", "/shop/hire-requests/" + r.getId(),
                    "TRAVEL_SET:" + r.getId(), null);
            hireRequests.notifyExtraDue(r, p);
        }
        return mapper.requestView(r, true);
    }

    @Transactional
    public HireRequestView cancel(UUID adminId, UUID requestId, String reason) {
        HireRequest r = lock(requestId);
        if (!HiringRules.OPEN.contains(r.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_STATE", "Ye request ab cancel nahi ho sakti");
        }
        String old = r.getStatus().name();
        hireRequests.cancelInternal(r, HireStatus.CANCELLED, adminId, reason.trim());
        audit.log(adminId, "HIRE_CANCELLED", "HIRE_REQUEST", r.getId(), old, "CANCELLED, reason=" + reason.trim());
        return mapper.requestView(r, false);
    }

    /** Accept karke gayab: kaam doosre influencer ko. Naya mehenga ho toh clientConsent zaroori. */
    @Transactional
    public HireRequestView reassign(UUID adminId, UUID requestId, ReassignRequest req) {
        HireRequest old = lock(requestId);
        if (old.getStatus() != HireStatus.ACCEPTED && old.getStatus() != HireStatus.AWAITING_PAYMENT
                && old.getStatus() != HireStatus.DISPUTED) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_STATE", "Is request ko reassign nahi kar sakte");
        }
        if (old.getInfluencerId().equals(req.influencerId())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "SAME_INFLUENCER", "Doosra influencer chuno");
        }
        PlanOrder o = lifecycle.lock(old.getOrderId());
        if (o.getStatus() == OrderStatus.REFUNDED) {
            throw new ApiException(HttpStatus.CONFLICT, "ORDER_REFUNDED", "Refund wale order par reassign nahi hota");
        }
        InfluencerProfile inf = influencers.findById(req.influencerId()).orElseThrow(() ->
                new ApiException(HttpStatus.NOT_FOUND, "INFLUENCER_NOT_FOUND", "Influencer nahi mila"));
        hireRequests.assertHireable(inf);

        if (requests.existsByOrderIdAndInfluencerIdAndStatusIn(o.getId(), inf.getId(), HiringRules.OPEN)) {
            throw new ApiException(HttpStatus.CONFLICT, "DUPLICATE_OPEN_REQUEST",
                    "Is influencer ko is plan mein pehle se ek request khuli hai");
        }
        long forInfluencer = requests.sumReservedForInfluencer(o.getId(), inf.getId(), HiringRules.DEAD);
        if (forInfluencer + old.getVideoCount() > o.getMaxPerInfluencer()) {
            throw new ApiException(HttpStatus.CONFLICT, "INFLUENCER_LIMIT",
                    "Ek influencer ko is plan mein maximum " + o.getMaxPerInfluencer() + " videos mil sakte hain");
        }
        ShopProfile shop = shops.findById(o.getShopId()).orElseThrow();
        Instant now = Instant.now();
        HireRequest fresh = hireRequests.build(o, shop, inf, old.getVideoCount(), old.getBrief(), now);
        if (fresh.getExtraPaise() > old.getExtraPaise() && !req.clientConsent()) {
            throw new ApiException(HttpStatus.CONFLICT, "CONSENT_REQUIRED",
                    "Naya influencer mehenga hai: pehle client ki sehmati lekar clientConsent=true bhejo");
        }

        hireRequests.cancelInternal(old, HireStatus.CANCELLED, adminId, "Reassign: " + req.reason().trim());
        fresh.setReassignedFromId(old.getId());
        requests.save(fresh);
        audit.log(adminId, "HIRE_REASSIGNED", "HIRE_REQUEST", old.getId(), old.getInfluencerId().toString(),
                inf.getId() + ", new request=" + fresh.getId() + ", reason=" + req.reason().trim());

        Parties p = partiesLookup.of(fresh);
        notifications.notify(p.influencerUserId(), NotificationType.HIRE_REQUESTED,
                p.shopName() + " ke " + fresh.getVideoCount() + " video ke kaam ke liye aapko chuna gaya hai. "
                        + "48 ghante ke andar accept ya reject karo.",
                "/influencer/requests/" + fresh.getId(), "HIRE_REQUESTED:" + fresh.getId(), "Nayi hire request");
        notifications.notify(p.shopUserId(), NotificationType.HIRE_REASSIGNED,
                "Aapke kaam ke liye naya influencer (" + p.influencerName() + ") chuna gaya hai.",
                "/shop/hire-requests/" + fresh.getId(), "HIRE_REASSIGNED:" + fresh.getId(), "Influencer badla gaya");
        return mapper.requestView(fresh, false);
    }

    /** COMPLETE: baaki videos approve maan kar request COMPLETED (payout). CANCEL: sirf jab koi video approved nahi. */
    @Transactional
    public HireRequestView resolveDispute(UUID adminId, UUID requestId, ResolveDisputeRequest req) {
        HireRequest r = lock(requestId);
        if (r.getStatus() != HireStatus.DISPUTED) {
            throw new ApiException(HttpStatus.CONFLICT, "NOT_DISPUTED", "Ye request dispute mein nahi hai");
        }
        String note = req.note().trim();
        if (req.decision() == DisputeDecision.COMPLETE) {
            Instant now = Instant.now();
            for (HireVideo v : videos.findByHireRequestIdOrderByCreatedAtAsc(r.getId())) {
                if (v.getStatus() != VideoStatus.APPROVED && v.getStatus() != VideoStatus.POSTED) {
                    v.setStatus(VideoStatus.APPROVED);
                    v.setApprovedAt(now);
                    v.setApproveBy(null);
                    v.setStatusChangedBy(adminId);
                    v.setStatusChangedAt(now);
                }
            }
            videos.flush();
            hireRequests.complete(r);
        } else {
            hireRequests.cancelInternal(r, HireStatus.CANCELLED, adminId, "Dispute: " + note);
        }
        audit.log(adminId, "HIRE_DISPUTE_RESOLVED", "HIRE_REQUEST", r.getId(), "DISPUTED",
                req.decision() + ", note=" + note);
        return mapper.requestView(r, true);
    }

    @Transactional(readOnly = true)
    public PageResponse<VideoView> videos(VideoStatus status, int page, int size) {
        return hireVideos.adminList(status, page, size);
    }

    private HireRequest lock(UUID requestId) {
        return requests.findByIdForUpdate(requestId).orElseThrow(this::notFound);
    }

    private ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "REQUEST_NOT_FOUND", "Request nahi mili");
    }
}