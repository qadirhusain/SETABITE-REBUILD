package com.setabite.backend.influencer.controller;

import com.setabite.backend.common.dto.PageResponse;
import com.setabite.backend.influencer.dto.PublicInfluencerDtos.DetailView;
import com.setabite.backend.influencer.dto.PublicInfluencerDtos.View;
import com.setabite.backend.influencer.service.PublicInfluencerService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/public/influencers")
@RequiredArgsConstructor
public class PublicInfluencerController {

    private final PublicInfluencerService service;

    @GetMapping
    public PageResponse<View> list(@RequestParam(required = false) String state,
                                   @RequestParam(required = false) String city,
                                   @RequestParam(required = false) String niche,
                                   @RequestParam(defaultValue = "0") int page,
                                   @RequestParam(defaultValue = "12") int size) {
        return service.list(state, city, niche, page, size);
    }

    @GetMapping("/{id}")
    public DetailView detail(@PathVariable UUID id) {
        return service.detail(id);
    }

    @GetMapping("/{id}/photo")
    public ResponseEntity<byte[]> photo(@PathVariable UUID id) {
        return PhotoResponses.publicImage(service.photo(id));
    }
}