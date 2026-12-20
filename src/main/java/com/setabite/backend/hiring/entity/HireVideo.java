package com.setabite.backend.hiring.entity;

import com.setabite.backend.common.entity.BaseEntity;
import com.setabite.backend.hiring.enums.VideoStatus;
import com.setabite.backend.hiring.enums.WorkStatus;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Getter
@Setter
@Entity
@Table(name = "hire_videos")
public class HireVideo extends BaseEntity {

    @Column(name = "hire_request_id", nullable = false, updatable = false)
    private UUID hireRequestId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private VideoStatus status = VideoStatus.SHOOT_PENDING;

    @Column(name = "raw_url", length = 500)
    private String rawUrl;

    @Column(name = "preview_url", length = 500)
    private String previewUrl;

    @Column(name = "issue_note", length = 500)
    private String issueNote;

    @Column(name = "ready_at")
    private Instant readyAt;

    @Column(name = "approve_by")
    private Instant approveBy;

    @Column(name = "approved_at")
    private Instant approvedAt;

    @Column(name = "reel_url", length = 300)
    private String reelUrl;

    @Column(name = "posted_at")
    private Instant postedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "ads_status", nullable = false, length = 20)
    private WorkStatus adsStatus = WorkStatus.PENDING;

    @Column(name = "views_delivered", nullable = false)
    private long viewsDelivered;

    @Column(name = "status_changed_by")
    private UUID statusChangedBy;

    @Column(name = "status_changed_at")
    private Instant statusChangedAt;

    @Version
    private Long version;
}