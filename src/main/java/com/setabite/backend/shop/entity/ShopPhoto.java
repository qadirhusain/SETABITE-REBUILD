package com.setabite.backend.shop.entity;

import com.setabite.backend.common.entity.BaseEntity;
import com.setabite.backend.shop.enums.ShopPhotoSlot;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.util.UUID;

@Getter
@Setter
@Entity
@Table(name = "shop_photos")
public class ShopPhoto extends BaseEntity {

    @Column(name = "shop_id", nullable = false, updatable = false)
    private UUID shopId;

    @Column(name = "file_key", nullable = false, length = 255)
    private String fileKey;

    @Column(name = "thumb_key", nullable = false, length = 255)
    private String thumbKey;

    @Column(name = "content_type", nullable = false, length = 50)
    private String contentType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ShopPhotoSlot slot;

    @Column(name = "is_board", nullable = false)
    private boolean board;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Column(name = "content_hash", nullable = false, length = 64, updatable = false)
    private String contentHash;
}