package com.setabite.backend.payment.service;

import com.setabite.backend.audit.service.AuditService;
import com.setabite.backend.common.dto.PageResponse;
import com.setabite.backend.common.exception.ApiException;
import com.setabite.backend.hiring.entity.HireRequest;
import com.setabite.backend.hiring.event.HireRequestCompletedEvent;
import com.setabite.backend.hiring.repository.HireRequestRepository;
import com.setabite.backend.influencer.entity.InfluencerProfile;
import com.setabite.backend.influencer.repository.InfluencerProfileRepository;
import com.setabite.backend.notification.enums.NotificationType;
import com.setabite.backend.notification.service.NotificationService;
import com.setabite.backend.payment.dto.PaymentDtos.PayoutView;
import com.setabite.backend.payment.entity.Payout;
import com.setabite.backend.payment.enums.PayoutStatus;
import com.setabite.backend.payment.repository.PaymentRepository;
import com.setabite.backend.payment.repository.PayoutRepository;
import com.setabite.backend.user.entity.User;
import com.setabite.backend.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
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
public class PayoutService {

    private final PayoutRepository payouts;
    private final HireRequestRepository requests;
    private final InfluencerProfileRepository influencers;
    private final UserRepository users;
    private final NotificationService notifications;
    private final AuditService audit;
    private final PaymentRepository payments;

    /** Request complete hote hi, usi transaction mein. */
    @EventListener
    public void onCompleted(HireRequestCompletedEvent event) {
        if (payouts.findByHireRequestId(event.hireRequestId()).isPresent()) {
            return;
        }
        HireRequest r = requests.findById(event.hireRequestId()).orElseThrow();
        Payout p = new Payout();
        p.setHireRequestId(r.getId());
        p.setInfluencerId(r.getInfluencerId());
        p.setAmountPaise(r.getRatePaise() * r.getVideoCount()
                + (r.getTravelPaise() == null ? 0L : r.getTravelPaise()));
        p.setUpiId(influencers.findById(r.getInfluencerId()).map(InfluencerProfile::getUpiId).orElse(null));
        if (payments.existsByPlanOrderIdAndDisputedAtIsNotNull(r.getOrderId())
                || payments.existsByHireRequestIdAndDisputedAtIsNotNull(r.getId())) {
            p.setStatus(PayoutStatus.ON_HOLD);
        }
        payouts.save(p);
    }

    @Transactional(readOnly = true)
    public PageResponse<PayoutView> list(PayoutStatus status, int page, int size) {
        PageRequest pageable = PageRequest.of(Math.max(page, 0), Math.clamp(size, 1, 100),
                Sort.by("createdAt").ascending());
        Page<Payout> result = status == null ? payouts.findAll(pageable) : payouts.findByStatus(status, pageable);
        return PageResponse.of(result, result.getContent().stream().map(this::view).toList());
    }

    @Transactional
    public PayoutView markPaid(UUID adminId, UUID id, String reference) {
        Payout p = lock(id);
        if (p.getStatus() != PayoutStatus.PENDING) {
            throw new ApiException(HttpStatus.CONFLICT, "PAYOUT_NOT_PENDING",
                    "Ye payout " + p.getStatus() + " hai, paid mark nahi ho sakta");
        }
        String ref = reference.trim();
        if (payouts.existsByUpiReference(ref)) {
            throw new ApiException(HttpStatus.CONFLICT, "REFERENCE_USED",
                    "Ye UPI reference pehle se kisi payout par laga hai");
        }
        InfluencerProfile inf = influencers.findById(p.getInfluencerId()).orElseThrow();
        if (inf.getUpiId() == null || inf.getUpiId().isBlank()) {
            throw new ApiException(HttpStatus.CONFLICT, "UPI_MISSING", "Influencer ne UPI ID nahi diya");
        }
        p.setUpiId(inf.getUpiId());                 // latest UPI, jis par paisa bheja
        p.setUpiReference(ref);
        p.setPaidBy(adminId);
        p.setPaidAt(Instant.now());
        p.setStatus(PayoutStatus.PAID);
        audit.log(adminId, "PAYOUT_PAID", "PAYOUT", p.getId(), "PENDING", "PAID, ref=" + ref);
        notifications.notify(inf.getUserId(), NotificationType.PAYOUT_PAID,
                "Rs " + p.getAmountPaise() / 100 + " ka payout bhej diya gaya. UPI reference: " + ref,
                "/influencer/earnings", "PAYOUT_PAID:" + p.getId(), "Payout bhej diya");
        return view(p);
    }

    @Transactional
    public PayoutView setHold(UUID adminId, UUID id, boolean hold) {
        Payout p = lock(id);
        PayoutStatus from = hold ? PayoutStatus.PENDING : PayoutStatus.ON_HOLD;
        PayoutStatus to = hold ? PayoutStatus.ON_HOLD : PayoutStatus.PENDING;
        if (p.getStatus() != from) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_STATE", "Payout " + p.getStatus() + " hai");
        }
        p.setStatus(to);
        audit.log(adminId, "PAYOUT_" + (hold ? "HELD" : "RELEASED"), "PAYOUT", p.getId(), from.name(), to.name());
        return view(p);
    }

    private Payout lock(UUID id) {
        return payouts.findByIdForUpdate(id).orElseThrow(() ->
                new ApiException(HttpStatus.NOT_FOUND, "PAYOUT_NOT_FOUND", "Payout nahi mila"));
    }

    private PayoutView view(Payout p) {
        InfluencerProfile inf = influencers.findById(p.getInfluencerId()).orElse(null);
        String name = inf == null ? null : users.findById(inf.getUserId()).map(User::getFullName).orElse(null);
        String upi = p.getStatus() == PayoutStatus.PAID || inf == null ? p.getUpiId() : inf.getUpiId();
        return new PayoutView(p.getId(), p.getHireRequestId(), p.getInfluencerId(), name, p.getAmountPaise(),
                upi, p.getStatus(), p.getUpiReference(), p.getPaidAt(), p.getCreatedAt());
    }
}