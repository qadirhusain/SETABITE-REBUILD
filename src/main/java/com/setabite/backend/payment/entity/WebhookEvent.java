package com.setabite.backend.payment.entity;

import com.setabite.backend.common.entity.BaseEntity;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

@Getter
@Setter
@Entity
@Table(name = "webhook_events")
public class WebhookEvent extends BaseEntity {

    @Column(name = "event_id", nullable = false, updatable = false, length = 100)
    private String eventId;

    @Column(nullable = false, length = 60)
    private String type;

    @Column(nullable = false, columnDefinition = "text")
    private String payload;

    @Column(name = "processed_at")
    private Instant processedAt;

    @Column(length = 500)
    private String error;

    @Column(nullable = false)
    private int attempts;
}