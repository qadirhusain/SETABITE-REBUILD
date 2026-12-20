package com.setabite.backend.influencer.service;

import com.setabite.backend.common.exception.ApiException;
import com.setabite.backend.influencer.dto.PublicInfluencerDtos.ShopListResponse;
import com.setabite.backend.influencer.dto.PublicInfluencerDtos.ShopView;
import com.setabite.backend.influencer.entity.InfluencerProfile;
import com.setabite.backend.influencer.enums.InfluencerStatus;
import com.setabite.backend.influencer.enums.ShopScope;
import com.setabite.backend.influencer.repository.InfluencerProfileRepository;
import com.setabite.backend.plan.entity.Plan;
import com.setabite.backend.plan.repository.PlanRepository;
import com.setabite.backend.shop.entity.ShopProfile;
import com.setabite.backend.shop.repository.ShopProfileRepository;
import com.setabite.backend.user.entity.User;
import com.setabite.backend.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ShopInfluencerService {

    private final InfluencerProfileRepository profiles;
    private final UserRepository userRepository;
    private final PlanRepository planRepository;
    private final PublicInfluencerService publicService;
    private final ShopProfileRepository shopProfiles;

    /**
     * Shopkeeper ki "same city" = state + city dono same. Shop verification profile (shop_profiles) bhari hai
     * toh wahan ki state/city, warna signup wali (users).
     */
    @Transactional(readOnly = true)
    public ShopListResponse list(UUID shopUserId, ShopScope scope, UUID planId, String niche, int page, int size) {
        User shop = userRepository.findById(shopUserId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "User nahi mila"));
        var shopProfile = shopProfiles.findByUserId(shopUserId)
                .filter(sp -> sp.getState() != null && sp.getCity() != null && !sp.getCity().isBlank());
        final String shopState = shopProfile.map(ShopProfile::getState).orElse(shop.getState());
        final String shopCity = shopProfile.map(ShopProfile::getCity).orElse(shop.getCity());
        if (shopState == null || shopCity == null || shopCity.isBlank()) {
            throw new ApiException(HttpStatus.CONFLICT, "LOCATION_MISSING",
                    "Pehle apni state aur city set karo");
        }

        long cap = capFor(planId);
        PageRequest pageable = PageRequest.of(Math.max(page, 0), Math.clamp(size, 1, 50),
                Sort.by(Sort.Order.desc("rankScore"), Sort.Order.desc("createdAt")));
        String n = niche == null ? "" : niche.trim().toLowerCase(Locale.ROOT);

        Page<InfluencerProfile> result = switch (scope) {
            case INCLUDED -> profiles.searchSameCity(InfluencerStatus.VERIFIED, shopState, shopCity,
                    cap, n, pageable);
            case SAME_CITY -> profiles.searchSameCity(InfluencerStatus.VERIFIED, shopState, shopCity,
                    0L, n, pageable);
            case OTHER_CITY -> profiles.searchOtherCity(InfluencerStatus.VERIFIED, shopState, shopCity,
                    n, pageable);
        };

        var views = publicService.toViews(result);
        var shopViews = views.items().stream().map(v -> {
            boolean sameCity = shopState.equals(v.state()) && shopCity.equals(v.city());
            boolean included = sameCity && v.feePerVideoPaise() != null && v.feePerVideoPaise() <= cap;
            return new ShopView(v, sameCity, included);
        }).toList();
        return new ShopListResponse(cap, new com.setabite.backend.common.dto.PageResponse<>(
                shopViews, views.page(), views.size(), views.totalElements(), views.totalPages()));
    }

    private long capFor(UUID planId) {
        if (planId == null) {
            return planRepository.maxActiveCap();
        }
        return planRepository.findById(planId).filter(Plan::isActive)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "PLAN_NOT_FOUND", "Plan nahi mila"))
                .getPerVideoCapPaise();
    }
}