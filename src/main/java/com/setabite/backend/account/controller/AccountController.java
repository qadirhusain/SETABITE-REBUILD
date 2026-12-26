package com.setabite.backend.account.controller;

import com.setabite.backend.account.dto.AccountDtos.*;
import com.setabite.backend.account.service.AccountDeletionService;
import com.setabite.backend.common.dto.MessageResponse;
import com.setabite.backend.security.AuthUser;
import com.setabite.backend.security.ClientIp;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/users/me/deletion")
@RequiredArgsConstructor
public class AccountController {

    private final AccountDeletionService service;

    @GetMapping
    public DeletionStatus status(@AuthenticationPrincipal AuthUser user) {
        return service.status(user.id());
    }

    @PostMapping
    public DeletionStatus request(@AuthenticationPrincipal AuthUser user,
                                  @Valid @RequestBody DeletionRequest body, HttpServletRequest http) {
        return service.request(user.id(), body, ClientIp.key(http));
    }

    @DeleteMapping
    public MessageResponse cancel(@AuthenticationPrincipal AuthUser user) {
        return service.cancel(user.id());
    }
}