package com.setabite.backend.hiring.entity;

import com.setabite.backend.common.entity.BaseEntity;
import com.setabite.backend.hiring.enums.ServiceType;
import com.setabite.backend.hiring.enums.WorkStatus;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Getter
@Setter
@Entity
@Table(name = "order_services")
public class OrderServiceItem extends BaseEntity {

    @Column(name = "order_id", nullable = false, updatable = false)
    private UUID orderId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, updatable = false)
    private ServiceType type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private WorkStatus status = WorkStatus.PENDING;

    @Column(columnDefinition = "text")
    private String details;

    @Column(name = "logo_file_key", length = 255)
    private String logoFileKey;

    @Column(name = "due_at")
    private Instant dueAt;

    @Column(name = "delivered_url", length = 500)
    private String deliveredUrl;

    @Version
    private Long version;
}