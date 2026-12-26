package com.setabite.backend.influencer.repository;

import com.setabite.backend.influencer.entity.InfluencerReel;
import com.setabite.backend.influencer.enums.InfluencerStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface InfluencerReelRepository extends JpaRepository<InfluencerReel, UUID> {

    List<InfluencerReel> findByInfluencerIdOrderBySortOrderAscCreatedAtAsc(UUID influencerId);

    long countByInfluencerId(UUID influencerId);

    boolean existsByInfluencerIdAndUrl(UUID influencerId, String url);

    // kisi doosre PENDING/VERIFIED influencer ne yahi reel lagayi hai?
    @Query("select count(r) > 0 from InfluencerReel r join InfluencerProfile p on p.id = r.influencerId "
            + "where r.url = :url and r.influencerId <> :influencerId and p.status in :statuses")
    boolean usedByOther(@Param("url") String url, @Param("influencerId") UUID influencerId,
                        @Param("statuses") Collection<InfluencerStatus> statuses);

    Optional<InfluencerReel> findByIdAndInfluencerId(UUID id, UUID influencerId);

    @Query("select coalesce(max(r.sortOrder), -1) from InfluencerReel r where r.influencerId = :id")
    int maxSortOrder(@Param("id") UUID influencerId);
}