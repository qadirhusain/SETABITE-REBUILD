package com.setabite.backend.hiring.service;

import com.setabite.backend.common.dto.PageResponse;
import com.setabite.backend.common.exception.ApiException;
import com.setabite.backend.hiring.dto.HiringDtos.*;
import com.setabite.backend.hiring.entity.HireRequest;
import com.setabite.backend.hiring.entity.HireVideo;
import com.setabite.backend.hiring.entity.PlanOrder;
import com.setabite.backend.hiring.enums.HireStatus;
import com.setabite.backend.hiring.enums.OrderStatus;
import com.setabite.backend.hiring.enums.VideoStatus;
import com.setabite.backend.hiring.event.HireRequestCancelledEvent;
import com.setabite.backend.hiring.event.HireRequestCompletedEvent;
import com.setabite.backend.hiring.repository.HireRequestRepository;
import com.setabite.backend.hiring.repository.HireVideoRepository;
import com.setabite.backend.hiring.repository.PlanOrderRepository;
import com.setabite.backend.hiring.service.HiringParties.Parties;
import com.setabite.backend.influencer.entity.InfluencerProfile;
import com.setabite.backend.influencer.enums.InfluencerStatus;
import com.setabite.backend.influencer.repository.InfluencerProfileRepository;
import com.setabite.backend.notification.enums.NotificationType;
import com.setabite.backend.notification.service.AdminNotifier;
import com.setabite.backend.notification.service.NotificationService;
import com.setabite.backend.payment.repository.PayoutRepository;
import com.setabite.backend.shop.entity.ShopProfile;
import com.setabite.backend.shop.repository.ShopProfileRepository;
import com.setabite.backend.user.entity.User;
import com.setabite.backend.user.enums.Role;
import com.setabite.backend.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class HireRequestService {

    private static final EnumSet<VideoStatus> DELIVERED = EnumSet.of(VideoStatus.APPROVED, VideoStatus.POSTED);

    private final PlanOrderRepository orders;
    private final HireRequestRepository requests;
    private final HireVideoRepository videos;
    private final ShopProfileRepository shops;
    private final InfluencerProfileRepository influencers;
    private final UserRepository users;
    private final HiringMapper mapper;
    private final HiringParties partiesLookup;
    private final OrderLifecycleService lifecycle;
    private final NotificationService notifications;
    private final ApplicationEventPublisher events;
    private final PayoutRepository payouts;
    private final AdminNotifier adminNotifier;

    // ===== shopkeeper: request banana =====

    /**
     * Credit "hold": order row lock ke saath, taaki do tab se credit do baar use na ho.
     */
    @Transactional
    public HireRequestView create(UUID userId, UUID orderId, CreateHireRequest req) {
        ShopProfile shop = shops.findByUserId(userId).orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN,
                "SHOP_NOT_FOUND", "Pehle shop profile banao"));
        assertNotLeaving(userId);
        PlanOrder o = lifecycle.lock(orderId);
        if (!o.getShopId().equals(shop.getId())) {
            throw new ApiException(HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND", "Order nahi mila");
        }
        Instant now = Instant.now();
        if (o.getStatus() != OrderStatus.ACTIVE) {
            throw new ApiException(HttpStatus.CONFLICT, "ORDER_NOT_ACTIVE", "Ye plan abhi active nahi hai");
        }
        if (o.getExpiresAt() == null || !o.getExpiresAt().isAfter(now)) {
            throw new ApiException(HttpStatus.CONFLICT, "ORDER_EXPIRED", "Plan ki validity khatam ho chuki hai");
        }

        InfluencerProfile inf = influencers.findById(req.influencerId()).orElseThrow(() ->
                new ApiException(HttpStatus.NOT_FOUND, "INFLUENCER_NOT_FOUND", "Influencer nahi mila"));
        assertHireable(inf);

        if (requests.existsByOrderIdAndInfluencerIdAndStatusIn(o.getId(), inf.getId(), HiringRules.OPEN)) {
            throw new ApiException(HttpStatus.CONFLICT, "DUPLICATE_OPEN_REQUEST",
                    "Is influencer ko is plan mein pehle se ek request khuli hai");
        }
        long reserved = requests.sumReserved(o.getId(), HiringRules.DEAD);
        long left = o.getVideoCount() - reserved;
        if (req.videoCount() > left) {
            throw new ApiException(HttpStatus.CONFLICT, "NOT_ENOUGH_CREDITS",
                    "Plan mein sirf " + Math.max(left, 0) + " video bache hain");
        }
        long forInfluencer = requests.sumReservedForInfluencer(o.getId(), inf.getId(), HiringRules.DEAD);
        if (forInfluencer + req.videoCount() > o.getMaxPerInfluencer()) {
            throw new ApiException(HttpStatus.CONFLICT, "INFLUENCER_LIMIT",
                    "Ek influencer ko is plan mein maximum " + o.getMaxPerInfluencer() + " videos mil sakte hain");
        }

        HireRequest r = build(o, shop, inf, req.videoCount(), req.brief(), now);
        requests.save(r);

        Parties p = partiesLookup.of(r);
        notifications.notify(p.influencerUserId(), NotificationType.HIRE_REQUESTED,
                p.shopName() + " ne aapko " + r.getVideoCount() + " video ke liye request bheji hai. "
                        + "48 ghante ke andar accept ya reject karo.",
                "/influencer/requests/" + r.getId(), "HIRE_REQUESTED:" + r.getId(), "Nayi hire request");
        return mapper.requestView(r, false);
    }

    public HireRequest build(PlanOrder o, ShopProfile shop, InfluencerProfile inf, int videoCount, String brief,
                             Instant now) {
        if (isBlank(shop.getState()) || isBlank(shop.getCity())) {
            throw new ApiException(HttpStatus.CONFLICT, "LOCATION_MISSING",
                    "Pehle shop profile mein state aur city bharo");
        }
        boolean sameCity = shop.getState().equalsIgnoreCase(inf.getState() == null ? "" : inf.getState())
                && shop.getCity().equalsIgnoreCase(inf.getCity() == null ? "" : inf.getCity());
        long rate = inf.getFeePerVideoPaise();
        HireRequest r = new HireRequest();
        r.setOrderId(o.getId());
        r.setInfluencerId(inf.getId());
        r.setVideoCount(videoCount);
        r.setRatePaise(rate);
        r.setExtraPaise(Math.max(rate - o.getPerVideoCapPaise(), 0L) * videoCount);
        r.setOtherCity(!sameCity);
        r.setBrief(HiringRules.clean(brief));
        r.setStatus(HireStatus.REQUESTED);
        r.setRespondBy(now.plus(HiringRules.RESPOND_WINDOW));
        return r;
    }

    public void assertHireable(InfluencerProfile inf) {
        User u = users.findById(inf.getUserId()).orElse(null);
        if (inf.getStatus() != InfluencerStatus.VERIFIED || u == null || u.isDisabled()
                || u.getDeletionRequestedAt() != null) {
            throw new ApiException(HttpStatus.CONFLICT, "INFLUENCER_UNAVAILABLE",
                    "Ye influencer abhi hire ke liye available nahi hai");
        }
        if (inf.getFeePerVideoPaise() == null || inf.getFeePerVideoPaise() <= 0) {
            throw new ApiException(HttpStatus.CONFLICT, "INFLUENCER_FEE_MISSING",
                    "Is influencer ne abhi apna rate set nahi kiya");
        }
    }

    // ===== influencer: jawab =====

    @Transactional
    public HireRequestView accept(UUID userId, UUID requestId) {
        HireRequest r = lockForInfluencer(userId, requestId);
        Instant now = Instant.now();
        if (r.getStatus() != HireStatus.REQUESTED) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_STATE", "Ye request ab accept nahi ho sakti");
        }
        if (r.getRespondBy() != null && r.getRespondBy().isBefore(now)) {
            throw new ApiException(HttpStatus.CONFLICT, "REQUEST_EXPIRED", "Jawab dene ka time khatam ho gaya");
        }
        assertNotLeaving(userId);
        r.setAcceptedAt(now);
        Parties p = partiesLookup.of(r);

        if (r.isOtherCity()) {
            r.setStatus(HireStatus.AWAITING_PAYMENT);
            r.setPayBy(null);
            notifications.notify(p.shopUserId(), NotificationType.HIRE_ACCEPTED,
                    p.influencerName() + " ne request accept kar li. Doosri city hone ke kaaran travel kharcha "
                            + "48 ghante ke andar tay hoga, uske baad payment ki detail aayegi.",
                    "/shop/hire-requests/" + r.getId(), "HIRE_ACCEPTED:" + r.getId(), "Request accept hui");
            adminNotifier.notifyAdmins(NotificationType.TRAVEL_CHARGE_PENDING,
                    "Doosri city ki request accept hui: 48 ghante mein travel kharcha daalo, warna cancel ho jayegi.",
                    "/admin/hire-requests/" + r.getId(), "TRAVEL_NEEDED:" + r.getId(), "Travel kharcha daalna hai");
        } else if (r.getExtraPaise() > 0) {
            r.setStatus(HireStatus.AWAITING_PAYMENT);
            r.setPayBy(now.plus(HiringRules.PAY_WINDOW));
            notifyExtraDue(r, p);
        } else {
            startShoot(r);
        }
        return mapper.requestView(r, true);
    }

    @Transactional
    public HireRequestView reject(UUID userId, UUID requestId, String reason) {
        HireRequest r = lockForInfluencer(userId, requestId);
        if (r.getStatus() != HireStatus.REQUESTED) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_STATE", "Ye request ab reject nahi ho sakti");
        }
        r.setStatus(HireStatus.REJECTED);
        r.setCancelReason(HiringRules.clean(reason));
        Parties p = partiesLookup.of(r);
        notifications.notify(p.shopUserId(), NotificationType.HIRE_REJECTED,
                p.influencerName() + " ne request reject kar di. Credit wapas mil gaya, doosra influencer chuno.",
                "/shop/hire-requests/" + r.getId(), "HIRE_REJECTED:" + r.getId(), "Request reject hui");
        return mapper.requestView(r, false);
    }

    // ===== shopkeeper: cancel / dispute =====

    @Transactional
    public HireRequestView shopCancel(UUID userId, UUID requestId, String reason) {
        HireRequest r = lockForShop(userId, requestId);
        if (r.getStatus() != HireStatus.REQUESTED) {
            throw new ApiException(HttpStatus.CONFLICT, "CANCEL_NOT_ALLOWED",
                    "Accept ke baad request sirf admin cancel kar sakta hai. Support se baat karo.");
        }
        cancelInternal(r, HireStatus.CANCELLED, userId, reason == null || reason.isBlank()
                ? "Shopkeeper ne cancel kiya" : reason.trim());
        return mapper.requestView(r, false);
    }

    @Transactional
    public HireRequestView raiseDispute(UUID userId, Role role, UUID requestId, String note) {
        HireRequest r = role == Role.INFLUENCER ? lockForInfluencer(userId, requestId) : lockForShop(userId, requestId);
        if (r.getStatus() != HireStatus.ACCEPTED) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_STATE",
                    "Dispute sirf chalu (accepted) kaam par ho sakta hai");
        }
        r.setStatus(HireStatus.DISPUTED);
        r.setDisputeNote(note.trim());
        Parties p = partiesLookup.of(r);
        UUID other = role == Role.INFLUENCER ? p.shopUserId() : p.influencerUserId();
        notifications.notify(other, NotificationType.HIRE_DISPUTED,
                "Is kaam par dispute uthaya gaya hai. Admin dekh raha hai, tab tak kaam ruka rahega.",
                role == Role.INFLUENCER ? "/shop/hire-requests/" + r.getId() : "/influencer/requests/" + r.getId(),
                "HIRE_DISPUTED:" + r.getId(), "Dispute uthaya gaya");
        return mapper.requestView(r, true);
    }

    // ===== V13 (payments) ke liye hooks =====

    /**
     * Extra payment ka server-side amount (GST ke saath). Frontend se amount kabhi nahi liya jaata.
     */
    @Transactional(readOnly = true)
    public long extraPayableFor(UUID userId, UUID requestId) {
        ShopProfile shop = shops.findByUserId(userId).orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN,
                "SHOP_NOT_FOUND", "Pehle shop profile banao"));
        HireRequest r = requests.findById(requestId).orElseThrow(this::notFound);
        PlanOrder o = orders.findById(r.getOrderId()).orElseThrow(this::notFound);
        if (!o.getShopId().equals(shop.getId())) {
            throw notFound();
        }
        if (r.getStatus() != HireStatus.AWAITING_PAYMENT || r.getPayBy() == null) {
            throw new ApiException(HttpStatus.CONFLICT, "PAYMENT_NOT_DUE", "Abhi is request ka payment due nahi hai");
        }
        Long payable = HiringRules.extraPayable(r);
        if (payable == null || payable <= 0) {
            throw new ApiException(HttpStatus.CONFLICT, "PAYMENT_NOT_DUE", "Abhi is request ka payment due nahi hai");
        }
        return payable;
    }

    /**
     * Extra payment verify hone par V13 call kare. Do baar call safe. Kisi aur status mein exception: V13 refund kare.
     */
    @Transactional
    public void markExtraPaid(UUID requestId) {
        HireRequest r = requests.findByIdForUpdate(requestId).orElseThrow(this::notFound);
        if (r.getStatus() == HireStatus.ACCEPTED || r.getStatus() == HireStatus.COMPLETED) {
            return;
        }
        if (r.getStatus() != HireStatus.AWAITING_PAYMENT) {
            throw new ApiException(HttpStatus.CONFLICT, "NOT_AWAITING_PAYMENT",
                    "Is request ka extra payment ab nahi liya ja sakta (status " + r.getStatus() + ")");
        }
        Parties p = partiesLookup.of(r);
        notifications.notify(p.influencerUserId(), NotificationType.EXTRA_PAYMENT_RECEIVED,
                p.shopName() + " ne extra payment kar diya. Ab shoot shuru kar sakte ho.",
                "/influencer/requests/" + r.getId(), "EXTRA_PAID:" + r.getId(), "Payment mil gaya");
        startShoot(r);
    }

    // ===== state helpers (dusre services bhi use karte hain) =====

    public void startShoot(HireRequest r) {
        Instant now = Instant.now();
        r.setStatus(HireStatus.ACCEPTED);
        if (r.getAcceptedAt() == null) {
            r.setAcceptedAt(now);
        }
        if (videos.countByHireRequestId(r.getId()) == 0) {
            List<HireVideo> rows = new ArrayList<>();
            for (int i = 0; i < r.getVideoCount(); i++) {
                HireVideo v = new HireVideo();
                v.setHireRequestId(r.getId());
                rows.add(v);
            }
            videos.saveAll(rows);
        }
        Parties p = partiesLookup.of(r);
        String text = "Request accept ho gayi aur " + r.getVideoCount() + " video ka shoot shuru ho sakta hai.";
        notifications.notify(p.shopUserId(), NotificationType.HIRE_ACCEPTED, p.influencerName() + ": " + text,
                "/shop/hire-requests/" + r.getId(), "HIRE_STARTED_SHOP:" + r.getId(), "Shoot shuru");
        notifications.notify(p.influencerUserId(), NotificationType.HIRE_ACCEPTED, text,
                "/influencer/requests/" + r.getId(), "HIRE_STARTED_INF:" + r.getId(), null);
    }

    public void complete(HireRequest r) {
        r.setStatus(HireStatus.COMPLETED);
        r.setCompletedAt(Instant.now());
        events.publishEvent(new HireRequestCompletedEvent(r.getId()));
        Parties p = partiesLookup.of(r);
        notifications.notify(p.influencerUserId(), NotificationType.HIRE_COMPLETED,
                "Saari videos approve ho gayi. Aapka payout admin process karega.",
                "/influencer/requests/" + r.getId(), "HIRE_DONE_INF:" + r.getId(), "Kaam poora hua");
        notifications.notify(p.shopUserId(), NotificationType.HIRE_COMPLETED,
                p.influencerName() + " ke saath saari videos poori ho gayi. Ab apne Instagram par post karo.",
                "/shop/hire-requests/" + r.getId(), "HIRE_DONE_SHOP:" + r.getId(), null);
        lifecycle.recheckCompletion(r.getOrderId());
    }

    /**
     * CANCELLED / TIMED_OUT: credit wapas, video rows hatti, V13 ko refund ka event. Request pehle se locked ho.
     */
    public void cancelInternal(HireRequest r, HireStatus end, UUID cancelledBy, String reason) {
        if (videos.countByHireRequestIdAndStatusIn(r.getId(), DELIVERED) > 0) {
            throw new ApiException(HttpStatus.CONFLICT, "HAS_APPROVED_VIDEOS",
                    "Isme approved videos hain: dispute resolve (complete) se hi band hoga");
        }
        r.setStatus(end);
        r.setCancelledBy(cancelledBy);
        r.setCancelReason(reason == null ? null : (reason.length() > 300 ? reason.substring(0, 300) : reason));
        videos.deleteAll(videos.findByHireRequestIdOrderByCreatedAtAsc(r.getId()));
        events.publishEvent(new HireRequestCancelledEvent(r.getId()));

        Parties p = partiesLookup.of(r);
        String text = "Hire request cancel ho gayi (" + (r.getCancelReason() == null ? "-" : r.getCancelReason())
                + "). Credit wapas mil gaya.";
        notifications.notify(p.shopUserId(), NotificationType.HIRE_CANCELLED, p.influencerName() + ": " + text,
                "/shop/hire-requests/" + r.getId(), "HIRE_CANCELLED_SHOP:" + r.getId(), "Request cancel hui");
        notifications.notify(p.influencerUserId(), NotificationType.HIRE_CANCELLED, text,
                "/influencer/requests/" + r.getId(), "HIRE_CANCELLED_INF:" + r.getId(), "Request cancel hui");
    }

    public void notifyExtraDue(HireRequest r, Parties p) {
        Long payable = HiringRules.extraPayable(r);
        String amount = payable == null ? "" : " (Rs " + payable / 100 + " GST ke saath)";
        notifications.notify(p.shopUserId(), NotificationType.EXTRA_PAYMENT_DUE,
                p.influencerName() + " ne request accept kar li. Plan ki limit se upar ka extra payment" + amount
                        + " 24 ghante ke andar karo, tabhi shoot shuru hoga.",
                "/shop/hire-requests/" + r.getId(), "EXTRA_DUE:" + r.getId() + ":" + r.getPayBy().toEpochMilli(),
                "Extra payment baaki");
    }

    // ===== jobs =====

    @Transactional
    public void timeoutIfDue(UUID requestId) {
        HireRequest r = requests.findByIdForUpdate(requestId).orElse(null);
        if (r == null || r.getStatus() != HireStatus.REQUESTED || r.getRespondBy() == null
                || r.getRespondBy().isAfter(Instant.now())) {
            return;
        }
        r.setStatus(HireStatus.TIMED_OUT);
        r.setCancelReason("48 ghante mein jawab nahi aaya");
        Parties p = partiesLookup.of(r);
        notifications.notify(p.shopUserId(), NotificationType.HIRE_TIMED_OUT,
                p.influencerName() + " ne 48 ghante mein jawab nahi diya. Credit wapas mil gaya, doosra influencer chuno.",
                "/shop/hire-requests/" + r.getId(), "HIRE_TIMEOUT_SHOP:" + r.getId(), "Request time out hui");
        notifications.notify(p.influencerUserId(), NotificationType.HIRE_TIMED_OUT,
                "Ek hire request par time par jawab nahi aaya, wo band ho gayi.",
                "/influencer/requests/" + r.getId(), "HIRE_TIMEOUT_INF:" + r.getId(), null);
    }

    @Transactional
    public void cancelUnpaidIfDue(UUID requestId) {
        HireRequest r = requests.findByIdForUpdate(requestId).orElse(null);
        if (r == null || r.getStatus() != HireStatus.AWAITING_PAYMENT || r.getPayBy() == null
                || r.getPayBy().isAfter(Instant.now())) {
            return;
        }
        cancelInternal(r, HireStatus.CANCELLED, null, "Extra payment 24 ghante mein nahi aayi");
    }

    /** Admin ne travel kharcha time par nahi daala: request band, shop ka credit wapas. */
    @Transactional
    public void cancelTravelPendingIfDue(UUID requestId) {
        HireRequest r = requests.findByIdForUpdate(requestId).orElse(null);
        if (r == null || r.getStatus() != HireStatus.AWAITING_PAYMENT || !r.isOtherCity()
                || r.getTravelPaise() != null || r.getAcceptedAt() == null
                || r.getAcceptedAt().plus(HiringRules.TRAVEL_WINDOW).isAfter(Instant.now())) {
            return;
        }
        cancelInternal(r, HireStatus.CANCELLED, null, "Travel kharcha 48 ghante mein tay nahi hua");
    }

    /** Influencer account delete maang raha hai: jin requests ka jawab nahi diya woh reject (credit wapas). */
    @Transactional
    public void rejectPendingForLeavingInfluencer(UUID influencerId) {
        for (HireRequest row : requests.findByInfluencerIdAndStatusIn(influencerId,
                EnumSet.of(HireStatus.REQUESTED))) {
            HireRequest r = requests.findByIdForUpdate(row.getId()).orElse(null);
            if (r == null || r.getStatus() != HireStatus.REQUESTED) {
                continue;
            }
            r.setStatus(HireStatus.REJECTED);
            r.setCancelReason("Influencer ab available nahi hai");
            Parties p = partiesLookup.of(r);
            notifications.notify(p.shopUserId(), NotificationType.HIRE_REJECTED,
                    p.influencerName() + " ab available nahi hai. Credit wapas mil gaya, doosra influencer chuno.",
                    "/shop/hire-requests/" + r.getId(), "HIRE_REJECTED:" + r.getId(), "Request reject hui");
        }
    }

    private void assertNotLeaving(UUID userId) {
        if (users.findById(userId).map(u -> u.getDeletionRequestedAt() != null).orElse(false)) {
            throw new ApiException(HttpStatus.CONFLICT, "DELETION_PENDING",
                    "Account delete request chalu hai. Aage kaam karna ho toh pehle use wapas lo");
        }
    }

    // ===== user disable =====

    /**
     * Khuli requests cancel (credit wapas). Approved videos wali request DISPUTED (admin dekhe).
     */
    @Transactional
    public void onUserDisabled(UUID userId, Role role, UUID adminId) {
        List<UUID> ids = new ArrayList<>();
        if (role == Role.INFLUENCER) {
            influencers.findByUserId(userId).ifPresent(inf -> requests
                    .findByInfluencerIdAndStatusIn(inf.getId(), HiringRules.OPEN).forEach(r -> ids.add(r.getId())));
        } else if (role == Role.SHOPKEEPER) {
            shops.findByUserId(userId).ifPresent(shop ->
                    ids.addAll(requests.findIdsByShopAndStatuses(shop.getId(), HiringRules.OPEN)));
        }
        for (UUID id : ids) {
            HireRequest r = requests.findByIdForUpdate(id).orElse(null);
            if (r == null || !HiringRules.OPEN.contains(r.getStatus())) {
                continue;
            }
            if (videos.countByHireRequestIdAndStatusIn(r.getId(), DELIVERED) > 0) {
                r.setStatus(HireStatus.DISPUTED);
                r.setDisputeNote("User account disable hua: admin dekhe");
            } else {
                cancelInternal(r, HireStatus.CANCELLED, adminId, "User account disable hua");
            }
        }
    }

    // ===== reads =====

    @Transactional(readOnly = true)
    public PageResponse<HireRequestView> listForShop(UUID userId, HireStatus status, int page, int size) {
        ShopProfile shop = shops.findByUserId(userId).orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN,
                "SHOP_NOT_FOUND", "Pehle shop profile banao"));
        PageRequest p = pageable(page, size);
        Page<HireRequest> result = status == null ? requests.findByShop(shop.getId(), p)
                : requests.findByShopAndStatus(shop.getId(), status, p);
        return PageResponse.of(result, mapper.requestViews(result.getContent(), false));
    }

    @Transactional(readOnly = true)
    public HireRequestView detailForShop(UUID userId, UUID requestId) {
        ShopProfile shop = shops.findByUserId(userId).orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN,
                "SHOP_NOT_FOUND", "Pehle shop profile banao"));
        HireRequest r = requests.findById(requestId).orElseThrow(this::notFound);
        PlanOrder o = orders.findById(r.getOrderId()).orElseThrow(this::notFound);
        if (!o.getShopId().equals(shop.getId())) {
            throw notFound();
        }
        return mapper.requestView(r, true);
    }

    @Transactional(readOnly = true)
    public PageResponse<HireRequestView> listForInfluencer(UUID userId, HireStatus status, int page, int size) {
        InfluencerProfile inf = influencerOf(userId);
        PageRequest p = pageable(page, size);
        Page<HireRequest> result = status == null ? requests.findByInfluencerId(inf.getId(), p)
                : requests.findByInfluencerIdAndStatus(inf.getId(), status, p);
        return PageResponse.of(result, mapper.requestViews(result.getContent(), false));
    }

    @Transactional(readOnly = true)
    public HireRequestView detailForInfluencer(UUID userId, UUID requestId) {
        InfluencerProfile inf = influencerOf(userId);
        HireRequest r = requests.findById(requestId).filter(x -> x.getInfluencerId().equals(inf.getId()))
                .orElseThrow(this::notFound);
        return mapper.requestView(r, true);
    }

    /**
     * Kamaai: approved videos x rate (+ travel request poori hone par). Payout status payouts table se.
     */
    @Transactional(readOnly = true)
    public EarningsView earnings(UUID userId) {
        InfluencerProfile inf = influencerOf(userId);
        List<HireRequest> list = requests.findByInfluencerIdAndStatusIn(inf.getId(),
                EnumSet.of(HireStatus.ACCEPTED, HireStatus.DISPUTED, HireStatus.COMPLETED));
        long total = 0;
        long completed = 0;
        List<EarningItem> items = new ArrayList<>();
        for (HireRequest r : list) {
            int approved = (int) videos.countByHireRequestIdAndStatusIn(r.getId(), DELIVERED);
            boolean done = r.getStatus() == HireStatus.COMPLETED;
            long earned = approved * r.getRatePaise() + (done && r.getTravelPaise() != null ? r.getTravelPaise() : 0L);
            total += earned;
            if (done) {
                completed++;
            }
            ShopProfile shop = orders.findById(r.getOrderId()).flatMap(o -> shops.findById(o.getShopId())).orElse(null);
            String payoutStatus = payouts.findByHireRequestId(r.getId())
                    .map(x -> x.getStatus().name()).orElse("PENDING");
            items.add(new EarningItem(r.getId(), shop == null ? null : shop.getShopName(), r.getStatus(),
                    r.getVideoCount(), approved, r.getRatePaise(), r.getTravelPaise(), earned, payoutStatus));
        }
        return new EarningsView(total, completed, items);
    }

    // ===== internal =====

    private HireRequest lockForInfluencer(UUID userId, UUID requestId) {
        InfluencerProfile inf = influencerOf(userId);
        return requests.findByIdForUpdate(requestId).filter(x -> x.getInfluencerId().equals(inf.getId()))
                .orElseThrow(this::notFound);
    }

    private HireRequest lockForShop(UUID userId, UUID requestId) {
        ShopProfile shop = shops.findByUserId(userId).orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN,
                "SHOP_NOT_FOUND", "Pehle shop profile banao"));
        HireRequest r = requests.findByIdForUpdate(requestId).orElseThrow(this::notFound);
        PlanOrder o = orders.findById(r.getOrderId()).orElseThrow(this::notFound);
        if (!o.getShopId().equals(shop.getId())) {
            throw notFound();
        }
        return r;
    }

    private InfluencerProfile influencerOf(UUID userId) {
        return influencers.findByUserId(userId).orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN,
                "INFLUENCER_NOT_FOUND", "Pehle influencer profile banao"));
    }

    private ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "REQUEST_NOT_FOUND", "Request nahi mili");
    }

    private PageRequest pageable(int page, int size) {
        return PageRequest.of(Math.max(page, 0), Math.clamp(size, 1, 50), Sort.by("createdAt").descending());
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}