package com.setabite.backend.hiring.service;

import com.setabite.backend.audit.service.AuditService;
import com.setabite.backend.common.dto.PageResponse;
import com.setabite.backend.common.exception.ApiException;
import com.setabite.backend.hiring.dto.HiringDtos.*;
import com.setabite.backend.hiring.entity.OrderServiceItem;
import com.setabite.backend.hiring.entity.PlanOrder;
import com.setabite.backend.hiring.enums.OrderStatus;
import com.setabite.backend.hiring.enums.WorkStatus;
import com.setabite.backend.hiring.repository.HireRequestRepository;
import com.setabite.backend.hiring.repository.OrderServiceItemRepository;
import com.setabite.backend.hiring.repository.PlanOrderRepository;
import com.setabite.backend.notification.enums.NotificationType;
import com.setabite.backend.notification.service.NotificationService;
import com.setabite.backend.payment.repository.PaymentRepository;
import com.setabite.backend.plan.entity.Plan;
import com.setabite.backend.plan.repository.PlanRepository;
import com.setabite.backend.shop.entity.ShopProfile;
import com.setabite.backend.shop.enums.ShopStatus;
import com.setabite.backend.shop.repository.ShopProfileRepository;
import com.setabite.backend.shop.service.ShopProfileService;
import com.setabite.backend.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class PlanOrderService {

    private final PlanOrderRepository orders;
    private final PlanRepository plans;
    private final HireRequestRepository requests;
    private final OrderServiceItemRepository services;
    private final ShopProfileRepository shops;
    private final ShopProfileService shopProfileService;
    private final OrderLifecycleService lifecycle;
    private final HiringMapper mapper;
    private final NotificationService notifications;
    private final AuditService audit;
    private final PaymentRepository payments;
    private final UserRepository users;

    // ===== shopkeeper =====

    /** Plan kharidne ka order (PENDING_PAYMENT). Payment V13 mein; payment verify hone par hi ACTIVE. */
    @Transactional
    public OrderView create(UUID userId, UUID planId) {
        ShopProfile verified = shopProfileService.requireVerified(userId);
        ShopProfile shop = shops.findByIdForUpdate(verified.getId()).orElseThrow();
        if (shop.getStatus() != ShopStatus.VERIFIED) {
            throw new ApiException(HttpStatus.FORBIDDEN, "SHOP_NOT_VERIFIED",
                    "Plan kharidne ke liye pehle shop verification poori karo");
        }
        if (users.findById(userId).map(u -> u.getDeletionRequestedAt() != null).orElse(false)) {
            throw new ApiException(HttpStatus.CONFLICT, "DELETION_PENDING",
                    "Account delete request chalu hai. Plan lena ho toh pehle use wapas lo");
        }
        Plan plan = plans.findById(planId).filter(Plan::isActive)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "PLAN_NOT_FOUND", "Plan nahi mila"));

        Optional<PlanOrder> pending = orders.findByShopIdAndPlanIdAndStatus(shop.getId(), plan.getId(),
                OrderStatus.PENDING_PAYMENT);
        if (pending.isPresent()) {
            return mapper.orderView(pending.get(), true);
        }

        PlanOrder o = new PlanOrder();
        o.setShopId(shop.getId());
        o.setPlanId(plan.getId());
        o.setPlanName(plan.getName());
        o.setPricePaise(plan.getPricePaise());
        o.setVideoCount(plan.getVideoCount());
        o.setViewsPerVideo(plan.getViewsPerVideo());
        o.setWebsiteIncluded(plan.isWebsiteIncluded());
        o.setValidityDays(plan.getValidityDays());
        o.setPerVideoCapPaise(plan.getPerVideoCapPaise());
        o.setMaxPerInfluencer(plan.getMaxPerInfluencer());
        o.setStatus(OrderStatus.PENDING_PAYMENT);
        orders.save(o);
        return mapper.orderView(o, true);
    }

    @Transactional
    public OrderView cancelPending(UUID userId, UUID orderId) {
        PlanOrder o = lockOwned(userId, orderId);
        if (o.getStatus() != OrderStatus.PENDING_PAYMENT) {
            throw new ApiException(HttpStatus.CONFLICT, "ORDER_NOT_PENDING",
                    "Sirf payment baaki wala order cancel ho sakta hai");
        }
        o.setStatus(OrderStatus.CANCELLED);
        return mapper.orderView(o, true);
    }

    @Transactional(readOnly = true)
    public PageResponse<OrderView> listForShop(UUID userId, int page, int size) {
        ShopProfile shop = shopOf(userId);
        Page<PlanOrder> result = orders.findByShopId(shop.getId(), pageable(page, size));
        return PageResponse.of(result, result.getContent().stream().map(o -> mapper.orderView(o, false)).toList());
    }

    @Transactional(readOnly = true)
    public OrderView detailForShop(UUID userId, UUID orderId) {
        ShopProfile shop = shopOf(userId);
        PlanOrder o = orders.findById(orderId).filter(x -> x.getShopId().equals(shop.getId()))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND", "Order nahi mila"));
        return mapper.orderView(o, true);
    }

    // ===== admin =====

    @Transactional(readOnly = true)
    public PageResponse<OrderView> adminList(OrderStatus status, int page, int size) {
        PageRequest p = pageable(page, size);
        Page<PlanOrder> result = status == null ? orders.findAll(p) : orders.findByStatus(status, p);
        return PageResponse.of(result, result.getContent().stream().map(o -> mapper.orderView(o, false)).toList());
    }

    @Transactional(readOnly = true)
    public OrderView adminDetail(UUID orderId) {
        PlanOrder o = orders.findById(orderId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND", "Order nahi mila"));
        return mapper.orderView(o, true);
    }

    @Transactional
    public OrderView extend(UUID adminId, UUID orderId, ExtendRequest req) {
        PlanOrder o = lifecycle.lock(orderId);
        if (o.getStatus() != OrderStatus.ACTIVE && o.getStatus() != OrderStatus.EXPIRED) {
            throw new ApiException(HttpStatus.CONFLICT, "ORDER_NOT_EXTENDABLE",
                    "Sirf ACTIVE ya EXPIRED order badhaya ja sakta hai");
        }
        if (payments.planWasRefunded(o.getId())) {
            throw new ApiException(HttpStatus.CONFLICT, "ORDER_REFUNDED", "Refund wala order extend nahi hota");
        }
        Instant now = Instant.now();
        Instant floor = o.getExpiresAt() != null && o.getExpiresAt().isAfter(now) ? o.getExpiresAt() : now;
        if (!req.newExpiresAt().isAfter(floor)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "DATE_NOT_FORWARD", "Nayi date aage ki honi chahiye");
        }
        String old = String.valueOf(o.getExpiresAt());
        o.setExpiresAt(req.newExpiresAt());
        if (o.getStatus() == OrderStatus.EXPIRED) {
            o.setStatus(OrderStatus.ACTIVE);
        }
        audit.log(adminId, "ORDER_EXTENDED", "PLAN_ORDER", o.getId(), old,
                req.newExpiresAt() + ", reason=" + req.reason().trim());
        shops.findById(o.getShopId()).ifPresent(s -> notifications.notify(s.getUserId(),
                NotificationType.ORDER_EXTENDED, o.getPlanName() + " plan ki validity badha di gayi hai.",
                "/shop/orders/" + o.getId(), "ORDER_EXTENDED:" + o.getId() + ":" + req.newExpiresAt().toEpochMilli(),
                "Plan ki validity badhi"));
        return mapper.orderView(o, true);
    }

    @Transactional
    public OrderView adminCancel(UUID adminId, UUID orderId, String reason) {
        PlanOrder o = lifecycle.lock(orderId);
        if (o.getStatus() != OrderStatus.PENDING_PAYMENT && o.getStatus() != OrderStatus.ACTIVE) {
            throw new ApiException(HttpStatus.CONFLICT, "ORDER_NOT_CANCELLABLE",
                    "Is status ka order cancel nahi ho sakta");
        }
        if (requests.sumReserved(o.getId(), HiringRules.DEAD) > 0) {
            throw new ApiException(HttpStatus.CONFLICT, "ORDER_HAS_REQUESTS",
                    "Pehle is order ki saari hire requests cancel karo");
        }
        String old = o.getStatus().name();
        o.setStatus(OrderStatus.CANCELLED);
        audit.log(adminId, "ORDER_CANCELLED", "PLAN_ORDER", o.getId(), old, "CANCELLED, reason=" + reason.trim());
        shops.findById(o.getShopId()).ifPresent(s -> notifications.notify(s.getUserId(),
                NotificationType.ORDER_CANCELLED, o.getPlanName() + " plan ka order cancel kar diya gaya hai.",
                "/shop/orders/" + o.getId(), "ORDER_CANCELLED:" + o.getId(), "Order cancel hua"));
        return mapper.orderView(o, true);
    }

    @Transactional
    public OrderView patchService(UUID adminId, UUID orderId, UUID serviceId, ServicePatchRequest req) {
        PlanOrder o = lifecycle.lock(orderId);
        OrderServiceItem s = services.findByIdAndOrderId(serviceId, orderId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "SERVICE_NOT_FOUND", "Service nahi mili"));
        String old = s.getStatus() + "|" + s.getDeliveredUrl();
        if (req.details() != null) {
            s.setDetails(HiringRules.clean(req.details()));
        }
        if (req.dueAt() != null) {
            s.setDueAt(req.dueAt());
        }
        if (req.deliveredUrl() != null) {
            s.setDeliveredUrl(HiringRules.clean(req.deliveredUrl()));
        }
        if (req.status() != null) {
            if (req.status() == WorkStatus.DONE && s.getDeliveredUrl() == null) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "DELIVERY_LINK_REQUIRED",
                        "DONE karne se pehle delivery link daalo");
            }
            s.setStatus(req.status());
        }
        audit.log(adminId, "ORDER_SERVICE_UPDATED", "ORDER_SERVICE", s.getId(), old,
                s.getStatus() + "|" + s.getDeliveredUrl());
        services.flush();
        lifecycle.recheckCompletion(o.getId());
        return mapper.orderView(o, true);
    }

    // ===== helpers =====

    private ShopProfile shopOf(UUID userId) {
        return shops.findByUserId(userId).orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN,
                "SHOP_NOT_FOUND", "Pehle shop profile banao"));
    }

    private PlanOrder lockOwned(UUID userId, UUID orderId) {
        ShopProfile shop = shopOf(userId);
        PlanOrder o = lifecycle.lock(orderId);
        if (!o.getShopId().equals(shop.getId())) {
            throw new ApiException(HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND", "Order nahi mila");
        }
        return o;
    }

    private PageRequest pageable(int page, int size) {
        return PageRequest.of(Math.max(page, 0), Math.clamp(size, 1, 50), Sort.by("createdAt").descending());
    }
}