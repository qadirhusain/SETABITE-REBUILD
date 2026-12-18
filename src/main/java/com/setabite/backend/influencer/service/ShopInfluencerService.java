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

    /**
     * Shopkeeper ki "same city" = users.state + users.city dono same (V1: signup ki dropdown wali).
     * Shop profile (verification) aane par yahin se wahan ka state/city lenge.
     */
    @Transactional(readOnly = true)
    public ShopListResponse list(UUID shopUserId, ShopScope scope, UUID planId, String niche, int page, int size) {
        User shop = userRepository.findById(shopUserId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "User nahi mila"));
        if (shop.getState() == null || shop.getCity() == null || shop.getCity().isBlank()) {
            throw new ApiException(HttpStatus.CONFLICT, "LOCATION_MISSING",
                    "Pehle apni state aur city set karo");
        }

        long cap = capFor(planId);
        PageRequest pageable = PageRequest.of(Math.max(page, 0), Math.clamp(size, 1, 50),
                Sort.by(Sort.Order.desc("rankScore"), Sort.Order.desc("createdAt")));
        String n = niche == null ? "" : niche.trim().toLowerCase(Locale.ROOT);

        Page<InfluencerProfile> result = switch (scope) {
            case INCLUDED -> profiles.searchSameCity(InfluencerStatus.VERIFIED, shop.getState(), shop.getCity(),
                    cap, n, pageable);
            case SAME_CITY -> profiles.searchSameCity(InfluencerStatus.VERIFIED, shop.getState(), shop.getCity(),
                    0L, n, pageable);
            case OTHER_CITY -> profiles.searchOtherCity(InfluencerStatus.VERIFIED, shop.getState(), shop.getCity(),
                    n, pageable);
        };

        var views = publicService.toViews(result);
        var shopViews = views.items().stream().map(v -> {
            boolean sameCity = shop.getState().equals(v.state()) && shop.getCity().equals(v.city());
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