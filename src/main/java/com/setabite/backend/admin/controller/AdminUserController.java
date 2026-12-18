package com.setabite.backend.admin.controller;

import com.setabite.backend.admin.dto.DisableUserRequest;
import com.setabite.backend.admin.service.AdminUserService;
import com.setabite.backend.common.dto.MessageResponse;
import com.setabite.backend.security.AuthUser;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/admin/users")
@RequiredArgsConstructor
public class AdminUserController {

    private final AdminUserService adminUserService;

    @PostMapping("/{id}/disable")
    public MessageResponse disable(@AuthenticationPrincipal AuthUser admin,
                                   @PathVariable UUID id,
                                   @Valid @RequestBody DisableUserRequest request) {
        return adminUserService.disable(admin.id(), id, request.getReason());
    }

    @PostMapping("/{id}/enable")
    public MessageResponse enable(@AuthenticationPrincipal AuthUser admin, @PathVariable UUID id) {
        return adminUserService.enable(admin.id(), id);
    }
}