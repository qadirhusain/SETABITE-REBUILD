package com.setabite.backend.hiring.controller;

import com.setabite.backend.common.dto.PageResponse;
import com.setabite.backend.hiring.dto.HiringDtos.*;
import com.setabite.backend.hiring.enums.HireStatus;
import com.setabite.backend.hiring.service.HireRequestService;
import com.setabite.backend.hiring.service.HireVideoService;
import com.setabite.backend.hiring.service.PlanOrderService;
import com.setabite.backend.security.AuthUser;
import com.setabite.backend.user.enums.Role;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/shop")
@RequiredArgsConstructor
public class ShopHiringController {

    private final PlanOrderService orders;
    private final HireRequestService hireRequests;
    private final HireVideoService hireVideos;

    @PostMapping("/orders")
    public OrderView createOrder(@AuthenticationPrincipal AuthUser user, @Valid @RequestBody CreateOrderRequest req) {
        return orders.create(user.id(), req.planId());
    }

    @GetMapping("/orders")
    public PageResponse<OrderView> listOrders(@AuthenticationPrincipal AuthUser user,
                                              @RequestParam(defaultValue = "0") int page,
                                              @RequestParam(defaultValue = "10") int size) {
        return orders.listForShop(user.id(), page, size);
    }

    @GetMapping("/orders/{id}")
    public OrderView order(@AuthenticationPrincipal AuthUser user, @PathVariable UUID id) {
        return orders.detailForShop(user.id(), id);
    }

    @PostMapping("/orders/{id}/cancel")
    public OrderView cancelOrder(@AuthenticationPrincipal AuthUser user, @PathVariable UUID id) {
        return orders.cancelPending(user.id(), id);
    }

    @PostMapping("/orders/{id}/hire-requests")
    public HireRequestView hire(@AuthenticationPrincipal AuthUser user, @PathVariable UUID id,
                                @Valid @RequestBody CreateHireRequest req) {
        return hireRequests.create(user.id(), id, req);
    }

    @GetMapping("/hire-requests")
    public PageResponse<HireRequestView> listRequests(@AuthenticationPrincipal AuthUser user,
                                                      @RequestParam(required = false) HireStatus status,
                                                      @RequestParam(defaultValue = "0") int page,
                                                      @RequestParam(defaultValue = "10") int size) {
        return hireRequests.listForShop(user.id(), status, page, size);
    }

    @GetMapping("/hire-requests/{id}")
    public HireRequestView request(@AuthenticationPrincipal AuthUser user, @PathVariable UUID id) {
        return hireRequests.detailForShop(user.id(), id);
    }

    @PostMapping("/hire-requests/{id}/cancel")
    public HireRequestView cancelRequest(@AuthenticationPrincipal AuthUser user, @PathVariable UUID id,
                                         @Valid @RequestBody(required = false) ReasonRequest body) {
        return hireRequests.shopCancel(user.id(), id, body == null ? null : body.reason());
    }

    @PostMapping("/hire-requests/{id}/dispute")
    public HireRequestView dispute(@AuthenticationPrincipal AuthUser user, @PathVariable UUID id,
                                   @Valid @RequestBody DisputeRequest body) {
        return hireRequests.raiseDispute(user.id(), Role.SHOPKEEPER, id, body.note());
    }

    @PostMapping("/hire-videos/{id}/approve")
    public VideoView approve(@AuthenticationPrincipal AuthUser user, @PathVariable UUID id) {
        return hireVideos.approve(user.id(), id);
    }

    @PostMapping("/hire-videos/{id}/problem")
    public VideoView problem(@AuthenticationPrincipal AuthUser user, @PathVariable UUID id,
                             @Valid @RequestBody IssueRequest body) {
        return hireVideos.reportProblem(user.id(), id, body.note());
    }

    @PostMapping("/hire-videos/{id}/post")
    public VideoView post(@AuthenticationPrincipal AuthUser user, @PathVariable UUID id,
                          @Valid @RequestBody PostRequest body) {
        return hireVideos.markPosted(user.id(), id, body.reelUrl());
    }
}