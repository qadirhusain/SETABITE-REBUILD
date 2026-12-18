package com.setabite.backend.influencer.controller;

import com.setabite.backend.influencer.dto.PublicInfluencerDtos.ShopListResponse;
import com.setabite.backend.influencer.enums.ShopScope;
import com.setabite.backend.influencer.service.ShopInfluencerService;
import com.setabite.backend.security.AuthUser;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/shop/influencers")
@RequiredArgsConstructor
public class ShopInfluencerController {

    private final ShopInfluencerService service;

    @GetMapping
    public ShopListResponse list(@AuthenticationPrincipal AuthUser user,
                                 @RequestParam(defaultValue = "INCLUDED") ShopScope scope,
                                 @RequestParam(required = false) UUID planId,
                                 @RequestParam(required = false) String niche,
                                 @RequestParam(defaultValue = "0") int page,
                                 @RequestParam(defaultValue = "12") int size) {
        return service.list(user.id(), scope, planId, niche, page, size);
    }
}