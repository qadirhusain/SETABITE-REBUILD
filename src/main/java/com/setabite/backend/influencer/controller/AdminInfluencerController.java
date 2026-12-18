package com.setabite.backend.influencer.controller;

import com.setabite.backend.common.dto.MessageResponse;
import com.setabite.backend.common.dto.PageResponse;
import com.setabite.backend.influencer.dto.AdminInfluencerDtos.*;
import com.setabite.backend.influencer.enums.InfluencerStatus;
import com.setabite.backend.influencer.service.AdminInfluencerService;
import com.setabite.backend.security.AuthUser;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/admin/influencers")
@RequiredArgsConstructor
public class AdminInfluencerController {

    private final AdminInfluencerService service;

    @GetMapping
    public PageResponse<Summary> list(@RequestParam(required = false) InfluencerStatus status,
                                      @RequestParam(defaultValue = "0") int page,
                                      @RequestParam(defaultValue = "20") int size) {
        return service.list(status, page, size);
    }

    @GetMapping("/{id}")
    public Detail detail(@PathVariable UUID id) {
        return service.detail(id);
    }

    @PostMapping("/{id}/approve")
    public MessageResponse approve(@AuthenticationPrincipal AuthUser admin, @PathVariable UUID id,
                                   @Valid @RequestBody ApproveRequest request) {
        return service.approve(admin.id(), id, request);
    }

    @PostMapping("/{id}/request-changes")
    public MessageResponse requestChanges(@AuthenticationPrincipal AuthUser admin, @PathVariable UUID id,
                                          @Valid @RequestBody DecisionRequest request) {
        return service.requestChanges(admin.id(), id, request);
    }

    @PostMapping("/{id}/reject")
    public MessageResponse reject(@AuthenticationPrincipal AuthUser admin, @PathVariable UUID id,
                                  @Valid @RequestBody DecisionRequest request) {
        return service.reject(admin.id(), id, request);
    }

    @PatchMapping("/{id}")
    public MessageResponse patch(@AuthenticationPrincipal AuthUser admin, @PathVariable UUID id,
                                 @Valid @RequestBody PatchRequest request) {
        return service.patch(admin.id(), id, request);
    }

    @GetMapping("/{id}/photo")
    public ResponseEntity<byte[]> photo(@PathVariable UUID id) {
        return PhotoResponses.privateImage(service.photo(id));
    }

    @DeleteMapping("/{id}/photo")
    public MessageResponse deletePhoto(@AuthenticationPrincipal AuthUser admin, @PathVariable UUID id) {
        return service.deletePhoto(admin.id(), id);
    }
}