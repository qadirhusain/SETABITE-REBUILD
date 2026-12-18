package com.setabite.backend.influencer.dto;

import com.setabite.backend.common.dto.PageResponse;
import com.setabite.backend.influencer.dto.InfluencerDtos.ReelResponse;

import java.util.List;
import java.util.UUID;

public final class PublicInfluencerDtos {

    private PublicInfluencerDtos() {
    }

    public record View(UUID id, String name, String state, String city, String niche, String languages,
                       String bio, Long followersCount, String instagramUsername, Long feePerVideoPaise,
                       boolean adminPick, String photoUrl) {
    }

    public record DetailView(View influencer, List<ReelResponse> reels) {
    }

    /** sameCity = shopkeeper ki city; includedInPlan = same city aur fee plan ki limit ke andar. */
    public record ShopView(View influencer, boolean sameCity, boolean includedInPlan) {
    }

    public record ShopListResponse(long perVideoCapPaise, PageResponse<ShopView> result) {
    }
}