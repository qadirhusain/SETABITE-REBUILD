package com.setabite.backend.influencer.repository;

import com.setabite.backend.influencer.entity.InfluencerReviewHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface InfluencerReviewHistoryRepository extends JpaRepository<InfluencerReviewHistory, UUID> {

    List<InfluencerReviewHistory> findByInfluencerIdOrderByCreatedAtDesc(UUID influencerId);
}