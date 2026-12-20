package com.setabite.backend.hiring.service;

import com.setabite.backend.hiring.entity.HireRequest;
import com.setabite.backend.hiring.entity.PlanOrder;
import com.setabite.backend.hiring.repository.PlanOrderRepository;
import com.setabite.backend.influencer.entity.InfluencerProfile;
import com.setabite.backend.influencer.repository.InfluencerProfileRepository;
import com.setabite.backend.shop.entity.ShopProfile;
import com.setabite.backend.shop.repository.ShopProfileRepository;
import com.setabite.backend.user.entity.User;
import com.setabite.backend.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
@RequiredArgsConstructor
public class HiringParties {

    public record Parties(UUID orderId, UUID shopUserId, String shopName, UUID influencerUserId,
                          String influencerName) {
    }

    private final PlanOrderRepository orders;
    private final ShopProfileRepository shops;
    private final InfluencerProfileRepository influencers;
    private final UserRepository users;

    public Parties of(HireRequest r) {
        PlanOrder o = orders.findById(r.getOrderId()).orElseThrow();
        ShopProfile shop = shops.findById(o.getShopId()).orElseThrow();
        InfluencerProfile inf = influencers.findById(r.getInfluencerId()).orElseThrow();
        String infName = users.findById(inf.getUserId()).map(User::getFullName).orElse("Influencer");
        return new Parties(o.getId(), shop.getUserId(), shop.getShopName() == null ? "Shop" : shop.getShopName(),
                inf.getUserId(), infName);
    }
}