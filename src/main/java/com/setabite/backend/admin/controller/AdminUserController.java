package com.setabite.backend.admin.controller;

import com.setabite.backend.account.service.AccountDeletionService;
import com.setabite.backend.admin.dto.AdminUserDtos.AccountState;
import com.setabite.backend.admin.dto.AdminUserDtos.UserDetail;
import com.setabite.backend.admin.dto.AdminUserDtos.UserSummary;
import com.setabite.backend.admin.dto.DisableUserRequest;
import com.setabite.backend.admin.service.AdminUserQueryService;
import com.setabite.backend.admin.service.AdminUserService;
import com.setabite.backend.common.dto.MessageResponse;
import com.setabite.backend.common.dto.PageResponse;
import com.setabite.backend.security.AuthUser;
import com.setabite.backend.user.enums.Role;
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
    private final AdminUserQueryService queryService;
    private final AccountDeletionService deletionService;

    @GetMapping
    public PageResponse<UserSummary> list(@RequestParam(required = false) String q,
                                          @RequestParam(required = false) Role role,
                                          @RequestParam(required = false) AccountState state,
                                          @RequestParam(defaultValue = "0") int page,
                                          @RequestParam(defaultValue = "20") int size) {
        return queryService.list(q, role, state, page, size);
    }

    @GetMapping("/{id}")
    public UserDetail detail(@PathVariable UUID id) {
        return queryService.detail(id);
    }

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

    /** Wapas nahi hota. Pending kaam/payment ho toh 409. */
    @PostMapping("/{id}/delete")
    public MessageResponse delete(@AuthenticationPrincipal AuthUser admin, @PathVariable UUID id,
                                  @Valid @RequestBody DisableUserRequest request) {
        return deletionService.adminDelete(admin.id(), id, request.getReason());
    }
}