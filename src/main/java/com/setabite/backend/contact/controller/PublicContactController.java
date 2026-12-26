package com.setabite.backend.contact.controller;

import com.setabite.backend.common.dto.MessageResponse;
import com.setabite.backend.contact.dto.ContactDtos.ContactRequest;
import com.setabite.backend.contact.service.ContactService;
import com.setabite.backend.security.AuthUser;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/public/contact")
@RequiredArgsConstructor
public class PublicContactController {

    private final ContactService service;

    /** Bina login bhi. Token ho toh message user se jud jaata hai. */
    @PostMapping
    public MessageResponse submit(@AuthenticationPrincipal AuthUser user, @Valid @RequestBody ContactRequest body) {
        return service.submit(user == null ? null : user.id(), body);
    }
}