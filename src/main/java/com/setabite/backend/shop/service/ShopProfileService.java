package com.setabite.backend.shop.service;

import com.setabite.backend.common.exception.ApiException;
import com.setabite.backend.location.entity.City;
import com.setabite.backend.location.service.CityService;
import com.setabite.backend.shop.dto.ShopDtos.ShopProfileResponse;
import com.setabite.backend.shop.dto.ShopDtos.UpdateShopRequest;
import com.setabite.backend.shop.entity.ShopProfile;
import com.setabite.backend.shop.entity.ShopReviewHistory;
import com.setabite.backend.shop.enums.ShopStatus;
import com.setabite.backend.shop.repository.ShopProfileRepository;
import com.setabite.backend.shop.repository.ShopReviewHistoryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ShopProfileService {

    private final ShopProfileRepository profiles;
    private final ShopReviewHistoryRepository history;
    private final CityService cityService;
    private final ShopLifecycle lifecycle;
    private final ShopReadiness readiness;
    private final ShopResponseAssembler assembler;

    @Transactional
    public ShopProfileResponse get(UUID userId) {
        return assembler.owner(lifecycle.load(userId, false));
    }

    public List<String> categories() {
        return ShopValidators.CATEGORIES;
    }

    @Transactional
    public ShopProfileResponse update(UUID userId, UpdateShopRequest r) {
        ShopProfile p = lifecycle.load(userId, true);
        lifecycle.assertNotLocked(p);

        City city = cityService.requireActive(r.state(), r.city());
        String name = ShopValidators.clean(r.shopName());
        String address = ShopValidators.clean(r.address());
        String gstin = ShopValidators.gstin(r.gstin());
        String maps = ShopValidators.mapsUrl(r.googleMapsUrl());

        boolean nameChanged = p.getShopName() != null && !name.equals(p.getShopName());
        boolean addressChanged = (p.getAddress() != null && !address.equals(p.getAddress()))
                || (p.getPincode() != null && !r.pincode().equals(p.getPincode()));
        boolean cityChanged = (p.getCity() != null && !city.getName().equals(p.getCity()))
                || (p.getState() != null && !city.getState().equals(p.getState()));
        boolean gstinChanged = !Objects.equals(gstin, p.getGstin());

        p.setShopName(name);
        p.setOwnerName(ShopValidators.clean(r.ownerName()));
        p.setCategory(ShopValidators.category(r.category()));
        p.setAddress(address);
        p.setState(city.getState());
        p.setCity(city.getName());
        p.setPincode(r.pincode());
        p.setGstin(gstin);
        p.setGoogleMapsUrl(maps);

        if (nameChanged || addressChanged || cityChanged || gstinChanged) {
            String what = nameChanged ? "shop ka naam" : cityChanged ? "city" : addressChanged ? "address" : "GSTIN";
            lifecycle.backToReview(p, what + " badla");
        }
        profiles.saveAndFlush(p);
        return assembler.owner(p);
    }

    @Transactional
    public ShopProfileResponse submit(UUID userId) {
        ShopProfile p = lifecycle.load(userId, true);
        if (p.getStatus() == ShopStatus.PENDING) {
            throw new ApiException(HttpStatus.CONFLICT, "ALREADY_PENDING", "Shop review mein hai");
        }
        if (p.getStatus() == ShopStatus.VERIFIED) {
            throw new ApiException(HttpStatus.CONFLICT, "ALREADY_VERIFIED", "Shop pehle se verified hai");
        }
        List<String> missing = readiness.missing(p);
        if (!missing.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PROFILE_INCOMPLETE",
                    "Submit se pehle yeh poora karo: " + String.join(", ", missing));
        }
        ShopStatus from = p.getStatus();
        p.setStatus(ShopStatus.PENDING);
        p.setSubmittedAt(Instant.now());
        p.setReviewNote(null);
        history.save(ShopReviewHistory.of(p.getId(), null, from, ShopStatus.PENDING, null));
        profiles.saveAndFlush(p);
        return assembler.owner(p);
    }

    @Transactional
    public ShopProfileResponse withdraw(UUID userId) {
        ShopProfile p = lifecycle.load(userId, true);
        if (p.getStatus() != ShopStatus.PENDING) {
            throw new ApiException(HttpStatus.CONFLICT, "NOT_PENDING", "Shop review mein nahi hai");
        }
        p.setStatus(ShopStatus.DRAFT);
        history.save(ShopReviewHistory.of(p.getId(), null, ShopStatus.PENDING, ShopStatus.DRAFT,
                "Shop owner ne submission wapas li"));
        profiles.saveAndFlush(p);
        return assembler.owner(p);
    }

    // ---------- doosre modules ke liye ----------

    @Transactional(readOnly = true)
    public ShopProfile requireVerified(UUID userId) {
        ShopProfile p = profiles.findByUserId(userId).orElse(null);
        if (p == null || p.getStatus() != ShopStatus.VERIFIED) {
            throw new ApiException(HttpStatus.FORBIDDEN, "SHOP_NOT_VERIFIED",
                    "Plan kharidne ke liye pehle shop verification poori karo");
        }
        return p;
    }

    @Transactional(readOnly = true)
    public java.util.Optional<ShopProfile> findByUserId(UUID userId) {
        return profiles.findByUserId(userId);
    }
}