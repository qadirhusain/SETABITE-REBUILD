package com.setabite.backend.hiring.controller;

import com.setabite.backend.hiring.dto.HiringDtos.ServiceView;
import com.setabite.backend.hiring.service.OrderLogoService;
import com.setabite.backend.security.AuthUser;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.UUID;

@RestController
@RequiredArgsConstructor
public class OrderLogoController {

    private static final String SHOP = "/api/shop/orders/{orderId}/services/{serviceId}/logo";
    private static final String ADMIN = "/api/admin/orders/{orderId}/services/{serviceId}/logo";

    private final OrderLogoService service;

    @PutMapping(value = SHOP, consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ServiceView upload(@AuthenticationPrincipal AuthUser user, @PathVariable UUID orderId,
                              @PathVariable UUID serviceId, @RequestParam("file") MultipartFile file) {
        return service.upload(user.id(), orderId, serviceId, file);
    }

    @DeleteMapping(SHOP)
    public ServiceView delete(@AuthenticationPrincipal AuthUser user, @PathVariable UUID orderId,
                              @PathVariable UUID serviceId) {
        return service.delete(user.id(), orderId, serviceId);
    }

    @GetMapping(SHOP)
    public ResponseEntity<byte[]> mine(@AuthenticationPrincipal AuthUser user, @PathVariable UUID orderId,
                                       @PathVariable UUID serviceId) {
        return png(service.ownerLogo(user.id(), orderId, serviceId));
    }

    @GetMapping(ADMIN)
    public ResponseEntity<byte[]> forAdmin(@PathVariable UUID orderId, @PathVariable UUID serviceId) {
        return png(service.adminLogo(orderId, serviceId));
    }

    private ResponseEntity<byte[]> png(byte[] data) {
        return ResponseEntity.ok()
                .contentType(MediaType.IMAGE_PNG)
                .header("X-Content-Type-Options", "nosniff")
                .cacheControl(CacheControl.noCache().cachePrivate())
                .body(data);
    }
}