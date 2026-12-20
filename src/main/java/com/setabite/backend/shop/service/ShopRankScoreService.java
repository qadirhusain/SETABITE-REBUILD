package com.setabite.backend.shop.service;

import com.setabite.backend.shop.entity.ShopProfile;
import com.setabite.backend.shop.enums.ShopStatus;
import com.setabite.backend.shop.repository.ShopPhotoRepository;
import com.setabite.backend.shop.repository.ShopProfileRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ShopRankScoreService {

    private static final int PAGE_SIZE = 200;

    private final ShopProfileRepository profiles;
    private final ShopPhotoRepository photos;

    public int compute(ShopProfile p, long photoCount, boolean hasBoard, int paidOrders, Instant now) {
        double photoPoints = 30.0 * Math.min(photoCount, ShopReadiness.MAX_PHOTOS) / ShopReadiness.MAX_PHOTOS;
        int boardPoints = hasBoard ? 10 : 0;
        int orderPoints = Math.min(30, paidOrders * 10);
        double freshness = 0;
        if (p.getFirstVerifiedAt() != null) {
            long days = Duration.between(p.getFirstVerifiedAt(), now).toDays();
            freshness = 30.0 * Math.max(0.0, (30.0 - days) / 30.0);
        }
        return (int) Math.round(photoPoints + boardPoints + orderPoints + freshness);
    }

    public int computeFor(ShopProfile p, Instant now) {
        return compute(p, photos.countByShopId(p.getId()), photos.countByShopIdAndBoardTrue(p.getId()) > 0,
                paidOrders(p.getId()), now);
    }

    public int paidOrders(UUID shopId) {
        return 0;
    }

    void refresh(ShopProfile p) {
        if (p.getStatus() == ShopStatus.VERIFIED) {
            profiles.updateRankScore(p.getId(), computeFor(p, Instant.now()));
        }
    }

    @Transactional
    public boolean recomputePage(int page) {
        Page<ShopProfile> batch = profiles.findByStatusOrderByIdAsc(ShopStatus.VERIFIED,
                PageRequest.of(page, PAGE_SIZE));
        Instant now = Instant.now();
        for (ShopProfile p : batch.getContent()) {
            profiles.updateRankScore(p.getId(), computeFor(p, now));
        }
        return batch.hasNext();
    }
}