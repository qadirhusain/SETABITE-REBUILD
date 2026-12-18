package com.setabite.backend.influencer.entity;

import com.setabite.backend.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.util.UUID;

@Getter
@Setter
@Entity
@Table(name = "influencer_reels")
public class InfluencerReel extends BaseEntity {

    @Column(name = "influencer_id", nullable = false, updatable = false)
    private UUID influencerId;

    @Column(nullable = false, length = 300)
    private String url;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;
}