package com.setabite.backend.hiring.controller;

import com.setabite.backend.common.dto.PageResponse;
import com.setabite.backend.hiring.dto.HiringDtos.*;
import com.setabite.backend.hiring.enums.HireStatus;
import com.setabite.backend.hiring.enums.OrderStatus;
import com.setabite.backend.hiring.enums.VideoStatus;
import com.setabite.backend.hiring.service.AdminHiringService;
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
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class AdminHiringController {

    private final PlanOrderService orders;
    private final AdminHiringService hiring;
    private final HireVideoService hireVideos;

    @GetMapping("/orders")
    public PageResponse<OrderView> listOrders(@RequestParam(required = false) OrderStatus status,
                                              @RequestParam(defaultValue = "0") int page,
                                              @RequestParam(defaultValue = "20") int size) {
        return orders.adminList(status, page, size);
    }

    @GetMapping("/orders/{id}")
    public OrderView order(@PathVariable UUID id) {
        return orders.adminDetail(id);
    }

    @PostMapping("/orders/{id}/extend")
    public OrderView extend(@AuthenticationPrincipal AuthUser admin, @PathVariable UUID id,
                            @Valid @RequestBody ExtendRequest body) {
        return orders.extend(admin.id(), id, body);
    }

    @PostMapping("/orders/{id}/cancel")
    public OrderView cancelOrder(@AuthenticationPrincipal AuthUser admin, @PathVariable UUID id,
                                 @Valid @RequestBody RequiredReasonRequest body) {
        return orders.adminCancel(admin.id(), id, body.reason());
    }

    @PatchMapping("/orders/{id}/services/{serviceId}")
    public OrderView patchService(@AuthenticationPrincipal AuthUser admin, @PathVariable UUID id,
                                  @PathVariable UUID serviceId, @Valid @RequestBody ServicePatchRequest body) {
        return orders.patchService(admin.id(), id, serviceId, body);
    }

    @GetMapping("/hire-requests")
    public PageResponse<HireRequestView> listRequests(@RequestParam(required = false) HireStatus status,
                                                      @RequestParam(defaultValue = "false") boolean awaitingTravel,
                                                      @RequestParam(defaultValue = "0") int page,
                                                      @RequestParam(defaultValue = "20") int size) {
        return hiring.list(status, awaitingTravel, page, size);
    }

    @GetMapping("/hire-requests/{id}")
    public HireRequestView request(@PathVariable UUID id) {
        return hiring.detail(id);
    }

    @PostMapping("/hire-requests/{id}/travel-charge")
    public HireRequestView travel(@AuthenticationPrincipal AuthUser admin, @PathVariable UUID id,
                                  @Valid @RequestBody TravelRequest body) {
        return hiring.setTravel(admin.id(), id, body.travelPaise());
    }

    @PostMapping("/hire-requests/{id}/reassign")
    public HireRequestView reassign(@AuthenticationPrincipal AuthUser admin, @PathVariable UUID id,
                                    @Valid @RequestBody ReassignRequest body) {
        return hiring.reassign(admin.id(), id, body);
    }

    @PostMapping("/hire-requests/{id}/cancel")
    public HireRequestView cancelRequest(@AuthenticationPrincipal AuthUser admin, @PathVariable UUID id,
                                         @Valid @RequestBody RequiredReasonRequest body) {
        return hiring.cancel(admin.id(), id, body.reason());
    }

    @PostMapping("/hire-requests/{id}/resolve-dispute")
    public HireRequestView resolveDispute(@AuthenticationPrincipal AuthUser admin, @PathVariable UUID id,
                                          @Valid @RequestBody ResolveDisputeRequest body) {
        return hiring.resolveDispute(admin.id(), id, body);
    }

    @GetMapping("/hire-videos")
    public PageResponse<VideoView> listVideos(@RequestParam(required = false) VideoStatus status,
                                              @RequestParam(defaultValue = "0") int page,
                                              @RequestParam(defaultValue = "20") int size) {
        return hiring.videos(status, page, size);
    }

    @PatchMapping("/hire-videos/{id}")
    public VideoView ads(@AuthenticationPrincipal AuthUser admin, @PathVariable UUID id,
                         @Valid @RequestBody AdsPatchRequest body) {
        return hireVideos.adminAds(admin.id(), id, body);
    }

    @PutMapping("/hire-videos/{id}/links")
    public VideoView links(@AuthenticationPrincipal AuthUser admin, @PathVariable UUID id,
                           @Valid @RequestBody VideoLinksRequest body) {
        return hireVideos.setLinks(admin.id(), Role.ADMIN, id, body);
    }

    @PostMapping("/hire-videos/{id}/shoot-done")
    public VideoView shootDone(@AuthenticationPrincipal AuthUser admin, @PathVariable UUID id,
                               @Valid @RequestBody(required = false) ShootDoneRequest body) {
        return hireVideos.shootDone(admin.id(), Role.ADMIN, id, body);
    }

    @PostMapping("/hire-videos/{id}/send-for-review")
    public VideoView sendForReview(@AuthenticationPrincipal AuthUser admin, @PathVariable UUID id) {
        return hireVideos.sendForReview(admin.id(), Role.ADMIN, id);
    }
}