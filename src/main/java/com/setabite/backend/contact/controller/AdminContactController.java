package com.setabite.backend.contact.controller;

import com.setabite.backend.common.dto.PageResponse;
import com.setabite.backend.contact.dto.ContactDtos.*;
import com.setabite.backend.contact.enums.ContactCategory;
import com.setabite.backend.contact.enums.ContactStatus;
import com.setabite.backend.contact.service.ContactService;
import com.setabite.backend.security.AuthUser;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/admin/contacts")
@RequiredArgsConstructor
public class AdminContactController {

    private final ContactService service;

    @GetMapping
    public PageResponse<ContactView> list(@RequestParam(required = false) ContactStatus status,
                                          @RequestParam(required = false) ContactCategory category,
                                          @RequestParam(defaultValue = "0") int page,
                                          @RequestParam(defaultValue = "20") int size) {
        return service.list(status, category, page, size);
    }

    @GetMapping("/{id}")
    public ContactView get(@PathVariable UUID id) {
        return service.get(id);
    }

    @PatchMapping("/{id}")
    public ContactView patch(@AuthenticationPrincipal AuthUser admin, @PathVariable UUID id,
                             @Valid @RequestBody ContactPatchRequest body) {
        return service.patch(admin.id(), id, body);
    }
}