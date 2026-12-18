package com.setabite.backend.influencer.controller;

import com.setabite.backend.influencer.dto.InfluencerDtos.*;
import com.setabite.backend.influencer.service.InfluencerProfileService;
import com.setabite.backend.security.AuthUser;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.UUID;

@RestController
@RequestMapping("/api/influencer")
@RequiredArgsConstructor
public class InfluencerController {

    private final InfluencerProfileService service;

    @GetMapping("/profile")
    public ProfileResponse get(@AuthenticationPrincipal AuthUser user) {
        return service.get(user.id());
    }

    @PutMapping("/profile")
    public ProfileResponse update(@AuthenticationPrincipal AuthUser user,
                                  @Valid @RequestBody UpdateProfileRequest request) {
        return service.update(user.id(), request);
    }

    @PostMapping("/profile/submit")
    public ProfileResponse submit(@AuthenticationPrincipal AuthUser user) {
        return service.submit(user.id());
    }

    @PostMapping("/profile/withdraw")
    public ProfileResponse withdraw(@AuthenticationPrincipal AuthUser user) {
        return service.withdraw(user.id());
    }

    @PutMapping("/payout-details")
    public ProfileResponse payoutDetails(@AuthenticationPrincipal AuthUser user,
                                         @Valid @RequestBody PayoutDetailsRequest request) {
        return service.updatePayoutDetails(user.id(), request);
    }

    @PostMapping("/reels")
    public ProfileResponse addReel(@AuthenticationPrincipal AuthUser user,
                                   @Valid @RequestBody ReelRequest request) {
        return service.addReel(user.id(), request);
    }

    @DeleteMapping("/reels/{id}")
    public ProfileResponse deleteReel(@AuthenticationPrincipal AuthUser user, @PathVariable UUID id) {
        return service.deleteReel(user.id(), id);
    }

    @PostMapping("/instagram/code")
    public InstagramCodeResponse instagramCode(@AuthenticationPrincipal AuthUser user) {
        return service.instagramCode(user.id());
    }

    @PutMapping(value = "/profile/photo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ProfileResponse uploadPhoto(@AuthenticationPrincipal AuthUser user,
                                       @RequestParam("file") MultipartFile file) {
        return service.uploadPhoto(user.id(), file);
    }

    @DeleteMapping("/profile/photo")
    public ProfileResponse deletePhoto(@AuthenticationPrincipal AuthUser user) {
        return service.deletePhoto(user.id());
    }

    @GetMapping("/profile/photo")
    public ResponseEntity<byte[]> ownPhoto(@AuthenticationPrincipal AuthUser user) {
        return PhotoResponses.privateImage(service.ownPhoto(user.id()));
    }
}