package com.setabite.backend.shop.entity;

import com.setabite.backend.common.entity.BaseEntity;
import com.setabite.backend.shop.enums.ShopStatus;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.util.UUID;

@Getter
@Setter
@Entity
@Table(name = "shop_review_history")
public class ShopReviewHistory extends BaseEntity {

    @Column(name = "shop_id", nullable = false, updatable = false)
    private UUID shopId;

    @Column(name = "admin_id")
    private UUID adminId;

    @Enumerated(EnumType.STRING)
    @Column(name = "from_status", length = 30)
    private ShopStatus fromStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "to_status", nullable = false, length = 30)
    private ShopStatus toStatus;

    @Column(length = 500)
    private String note;

    public static ShopReviewHistory of(UUID shopId, UUID adminId, ShopStatus from, ShopStatus to, String note) {
        ShopReviewHistory h = new ShopReviewHistory();
        h.shopId = shopId;
        h.adminId = adminId;
        h.fromStatus = from;
        h.toStatus = to;
        h.note = note;
        return h;
    }
}