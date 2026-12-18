package com.setabite.backend.influencer.entity;

import com.setabite.backend.common.entity.BaseEntity;
import com.setabite.backend.influencer.enums.InfluencerStatus;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.util.UUID;

@Getter
@Setter
@Entity
@Table(name = "influencer_review_history")
public class InfluencerReviewHistory extends BaseEntity {

    @Column(name = "influencer_id", nullable = false, updatable = false)
    private UUID influencerId;

    // null = influencer ne khud kiya (submit / withdraw / edit)
    @Column(name = "admin_id")
    private UUID adminId;

    @Enumerated(EnumType.STRING)
    @Column(name = "from_status", length = 30)
    private InfluencerStatus fromStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "to_status", nullable = false, length = 30)
    private InfluencerStatus toStatus;

    @Column(length = 500)
    private String note;

    public static InfluencerReviewHistory of(UUID influencerId, UUID adminId, InfluencerStatus from,
                                             InfluencerStatus to, String note) {
        InfluencerReviewHistory h = new InfluencerReviewHistory();
        h.influencerId = influencerId;
        h.adminId = adminId;
        h.fromStatus = from;
        h.toStatus = to;
        h.note = note;
        return h;
    }
}