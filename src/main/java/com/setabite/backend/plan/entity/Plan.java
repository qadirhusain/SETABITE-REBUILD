package com.setabite.backend.plan.entity;

import com.setabite.backend.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "plans")
public class Plan extends BaseEntity {

    @Column(nullable = false, length = 50)
    private String name;

    @Column(name = "price_paise", nullable = false)
    private long pricePaise;

    @Column(name = "video_count", nullable = false)
    private int videoCount;

    @Column(name = "views_per_video", nullable = false)
    private int viewsPerVideo;

    @Column(name = "website_included", nullable = false)
    private boolean websiteIncluded;

    @Column(name = "validity_days", nullable = false)
    private int validityDays;

    @Column(name = "per_video_cap_paise", nullable = false)
    private long perVideoCapPaise;

    @Column(name = "max_per_influencer", nullable = false)
    private int maxPerInfluencer;

    @Column(nullable = false)
    private boolean active = true;
}