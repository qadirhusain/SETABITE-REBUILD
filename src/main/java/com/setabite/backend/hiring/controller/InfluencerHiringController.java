package com.setabite.backend.hiring.controller;

import com.setabite.backend.common.dto.PageResponse;
import com.setabite.backend.hiring.dto.HiringDtos.*;
import com.setabite.backend.hiring.enums.HireStatus;
import com.setabite.backend.hiring.service.HireRequestService;
import com.setabite.backend.hiring.service.HireVideoService;
import com.setabite.backend.security.AuthUser;
import com.setabite.backend.user.enums.Role;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/influencer")
@RequiredArgsConstructor
public class InfluencerHiringController {

    private final HireRequestService hireRequests;
    private final HireVideoService hireVideos;

    @GetMapping("/requests")
    public PageResponse<HireRequestView> list(@AuthenticationPrincipal AuthUser user,
                                              @RequestParam(required = false) HireStatus status,
                                              @RequestParam(defaultValue = "0") int page,
                                              @RequestParam(defaultValue = "10") int size) {
        return hireRequests.listForInfluencer(user.id(), status, page, size);
    }

    @GetMapping("/requests/{id}")
    public HireRequestView get(@AuthenticationPrincipal AuthUser user, @PathVariable UUID id) {
        return hireRequests.detailForInfluencer(user.id(), id);
    }

    @PostMapping("/requests/{id}/accept")
    public HireRequestView accept(@AuthenticationPrincipal AuthUser user, @PathVariable UUID id) {
        return hireRequests.accept(user.id(), id);
    }

    @PostMapping("/requests/{id}/reject")
    public HireRequestView reject(@AuthenticationPrincipal AuthUser user, @PathVariable UUID id,
                                  @Valid @RequestBody(required = false) ReasonRequest body) {
        return hireRequests.reject(user.id(), id, body == null ? null : body.reason());
    }

    @PostMapping("/requests/{id}/dispute")
    public HireRequestView dispute(@AuthenticationPrincipal AuthUser user, @PathVariable UUID id,
                                   @Valid @RequestBody DisputeRequest body) {
        return hireRequests.raiseDispute(user.id(), Role.INFLUENCER, id, body.note());
    }

    @PutMapping("/hire-videos/{id}/links")
    public VideoView links(@AuthenticationPrincipal AuthUser user, @PathVariable UUID id,
                           @Valid @RequestBody VideoLinksRequest body) {
        return hireVideos.setLinks(user.id(), Role.INFLUENCER, id, body);
    }

    @PostMapping("/hire-videos/{id}/shoot-done")
    public VideoView shootDone(@AuthenticationPrincipal AuthUser user, @PathVariable UUID id,
                               @Valid @RequestBody(required = false) ShootDoneRequest body) {
        return hireVideos.shootDone(user.id(), Role.INFLUENCER, id, body);
    }

    @PostMapping("/hire-videos/{id}/send-for-review")
    public VideoView sendForReview(@AuthenticationPrincipal AuthUser user, @PathVariable UUID id) {
        return hireVideos.sendForReview(user.id(), Role.INFLUENCER, id);
    }

    @GetMapping("/earnings")
    public EarningsView earnings(@AuthenticationPrincipal AuthUser user) {
        return hireRequests.earnings(user.id());
    }
}