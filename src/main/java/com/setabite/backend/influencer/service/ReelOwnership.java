package com.setabite.backend.influencer.service;

import com.setabite.backend.common.db.AdvisoryLock;
import com.setabite.backend.common.exception.ApiException;
import com.setabite.backend.influencer.entity.InfluencerReel;
import com.setabite.backend.influencer.enums.InfluencerStatus;
import com.setabite.backend.influencer.repository.InfluencerReelRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.util.EnumSet;
import java.util.UUID;

/**
 * Ek reel ek hi influencer ki. Sirf PENDING/VERIFIED profile reel "rokti" hai, warna koi bhi draft bana kar
 * doosre ki reel block kar deta. URL par advisory lock: do log ek saath submit karein toh ek hi paas ho.
 */
@Component
@RequiredArgsConstructor
public class ReelOwnership {

    private static final EnumSet<InfluencerStatus> OWNING =
            EnumSet.of(InfluencerStatus.PENDING, InfluencerStatus.VERIFIED);

    private final InfluencerReelRepository reels;
    private final AdvisoryLock advisoryLock;

    public void assertFree(String url, UUID influencerId) {
        advisoryLock.lock("reel:" + url);
        if (reels.usedByOther(url, influencerId, OWNING)) {
            throw new ApiException(HttpStatus.CONFLICT, "REEL_USED_BY_OTHER",
                    "Yeh reel kisi aur influencer ki profile mein lagi hai: " + url
                            + " (apni hai toh support se baat karo)");
        }
    }

    /** Submit/approve ke waqt saari reels. URL ke order mein lock, taaki deadlock na ho. */
    public void assertAllFree(UUID influencerId) {
        reels.findByInfluencerIdOrderBySortOrderAscCreatedAtAsc(influencerId).stream()
                .map(InfluencerReel::getUrl)
                .sorted()
                .forEach(url -> assertFree(url, influencerId));
    }
}