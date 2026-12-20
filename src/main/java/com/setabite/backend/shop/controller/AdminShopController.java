package com.setabite.backend.shop.controller;

import com.setabite.backend.common.dto.MessageResponse;
import com.setabite.backend.common.dto.PageResponse;
import com.setabite.backend.security.AuthUser;
import com.setabite.backend.shop.dto.ShopDtos.*;
import com.setabite.backend.shop.enums.ShopStatus;
import com.setabite.backend.shop.service.AdminShopService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/admin/shops")
@RequiredArgsConstructor
public class AdminShopController {

    private final AdminShopService service;

    @GetMapping
    public PageResponse<AdminSummary> list(@RequestParam(required = false) ShopStatus status,
                                           @RequestParam(defaultValue = "0") int page,
                                           @RequestParam(defaultValue = "20") int size) {
        return service.list(status, page, size);
    }

    @GetMapping("/{id}")
    public AdminDetail detail(@PathVariable UUID id) {
        return service.detail(id);
    }

    @GetMapping("/{id}/documents/{docId}")
    public ResponseEntity<byte[]> document(@PathVariable UUID id, @PathVariable UUID docId) {
        return PrivateFileResponses.document(service.document(id, docId));
    }

    @GetMapping("/{id}/photos/{photoId}")
    public ResponseEntity<byte[]> photo(@PathVariable UUID id, @PathVariable UUID photoId,
                                        @RequestParam(value = "thumb", defaultValue = "false") boolean thumb) {
        return PrivateFileResponses.image(service.photo(id, photoId, thumb));
    }

    @PostMapping("/{id}/approve")
    public MessageResponse approve(@AuthenticationPrincipal AuthUser admin, @PathVariable UUID id,
                                   @Valid @RequestBody AdminApproveRequest request) {
        return service.approve(admin.id(), id, request);
    }

    @PostMapping("/{id}/request-changes")
    public MessageResponse requestChanges(@AuthenticationPrincipal AuthUser admin, @PathVariable UUID id,
                                          @Valid @RequestBody AdminDecisionRequest request) {
        return service.requestChanges(admin.id(), id, request);
    }

    @PostMapping("/{id}/reject")
    public MessageResponse reject(@AuthenticationPrincipal AuthUser admin, @PathVariable UUID id,
                                  @Valid @RequestBody AdminDecisionRequest request) {
        return service.reject(admin.id(), id, request);
    }

    @DeleteMapping("/{id}/photos/{photoId}")
    public MessageResponse deletePhoto(@AuthenticationPrincipal AuthUser admin, @PathVariable UUID id,
                                       @PathVariable UUID photoId, @RequestParam String reason) {
        return service.deletePhoto(admin.id(), id, photoId, reason);
    }
}