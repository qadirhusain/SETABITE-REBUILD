package com.setabite.backend.influencer.service;

import com.setabite.backend.influencer.entity.InfluencerProfile;
import com.setabite.backend.influencer.enums.InfluencerStatus;
import com.setabite.backend.influencer.repository.InfluencerProfileRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class RankScoreService {

    private static final int PAGE_SIZE = 200;

    private final InfluencerProfileRepository profiles;

    /** Completeness 30 + followers 25 + pichhle 90 din ke hires 25 + freshness 20 = max 100. */
    public int compute(InfluencerProfile p, int hiresLast90Days, Instant now) {
        int completeness = 0;
        if (notBlank(p.getBio())) completeness += 8;
        if (notBlank(p.getInstagramUsername())) completeness += 6;
        if (p.getPhotoKey() != null) completeness += 4;                  // YouTube ke points photo ko
        if (p.getFollowersCount() != null && p.getFollowersCount() > 0) completeness += 6;
        if (p.getFeePerVideoPaise() != null && p.getFeePerVideoPaise() > 0) completeness += 6;

        long followers = p.getFollowersCount() == null ? 0 : p.getFollowersCount();
        double followerPoints = Math.min(25.0, 25.0 * Math.log10(1.0 + followers) / 6.0);   // 10 lakh = 25

        int hirePoints = Math.min(25, hiresLast90Days * 5);

        double freshness = 0;
        if (p.getFirstVerifiedAt() != null) {                            // dobara verify hone par boost dobara nahi
            long days = Duration.between(p.getFirstVerifiedAt(), now).toDays();
            freshness = 20.0 * Math.max(0.0, (30.0 - days) / 30.0);
        }
        return (int) Math.round(completeness + followerPoints + hirePoints + freshness);
    }

    /** V10 (hire_requests) ke baad yahan accepted/completed hires ginenge. Abhi 0. */
    public int hiresLast90Days(UUID influencerId) {
        return 0;
    }

    @Transactional
    public boolean recomputePage(int page) {
        Page<InfluencerProfile> batch = profiles.findByStatus(InfluencerStatus.VERIFIED,
                PageRequest.of(page, PAGE_SIZE));
        Instant now = Instant.now();
        for (InfluencerProfile p : batch.getContent()) {
            profiles.updateRankScore(p.getId(), compute(p, hiresLast90Days(p.getId()), now));
        }
        return batch.hasNext();
    }

    private boolean notBlank(String s) {
        return s != null && !s.isBlank();
    }
}