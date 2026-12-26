package com.setabite.backend.hiring.service;

import com.setabite.backend.hiring.dto.HiringDtos.*;
import com.setabite.backend.hiring.entity.HireRequest;
import com.setabite.backend.hiring.entity.HireVideo;
import com.setabite.backend.hiring.entity.OrderServiceItem;
import com.setabite.backend.hiring.entity.PlanOrder;
import com.setabite.backend.hiring.repository.HireRequestRepository;
import com.setabite.backend.hiring.repository.HireVideoRepository;
import com.setabite.backend.hiring.repository.OrderServiceItemRepository;
import com.setabite.backend.hiring.repository.PlanOrderRepository;
import com.setabite.backend.influencer.entity.InfluencerProfile;
import com.setabite.backend.influencer.repository.InfluencerProfileRepository;
import com.setabite.backend.shop.entity.ShopProfile;
import com.setabite.backend.shop.repository.ShopProfileRepository;
import com.setabite.backend.user.entity.User;
import com.setabite.backend.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class HiringMapper {

    private final PlanOrderRepository orders;
    private final HireRequestRepository requests;
    private final HireVideoRepository videos;
    private final OrderServiceItemRepository services;
    private final InfluencerProfileRepository influencers;
    private final ShopProfileRepository shops;
    private final UserRepository users;

    public int creditsLeft(PlanOrder o) {
        long reserved = requests.sumReserved(o.getId(), HiringRules.DEAD);
        return (int) Math.max(0, o.getVideoCount() - reserved);
    }

    public OrderView orderView(PlanOrder o, boolean withServices) {
        ShopProfile shop = shops.findById(o.getShopId()).orElse(null);
        List<ServiceView> svc = withServices
                ? services.findByOrderId(o.getId()).stream().map(this::serviceView).toList()
                : List.of();
        return new OrderView(o.getId(), o.getShopId(), shop == null ? null : shop.getShopName(), o.getPlanId(),
                o.getPlanName(), o.getPricePaise(), o.getVideoCount(), creditsLeft(o), o.getViewsPerVideo(),
                o.isWebsiteIncluded(), o.getPerVideoCapPaise(), o.getMaxPerInfluencer(), o.getStatus(),
                o.getStartsAt(), o.getExpiresAt(), o.getCreatedAt(), svc);
    }

    public ServiceView serviceView(OrderServiceItem s) {
        return new ServiceView(s.getId(), s.getType(), s.getStatus(), s.getDetails(), s.getDueAt(),
                s.getDeliveredUrl(), s.getLogoFileKey() != null);
    }

    public VideoView videoView(HireVideo v) {
        return new VideoView(v.getId(), v.getStatus(), v.getRawUrl(), v.getPreviewUrl(), v.getIssueNote(),
                v.getReadyAt(), v.getApproveBy(), v.getApprovedAt(), v.getReelUrl(), v.getPostedAt(),
                v.getAdsStatus(), v.getViewsDelivered());
    }

    public HireRequestView requestView(HireRequest r, boolean withVideos) {
        PlanOrder o = orders.findById(r.getOrderId()).orElseThrow();
        ShopProfile shop = shops.findById(o.getShopId()).orElse(null);
        InfluencerProfile inf = influencers.findById(r.getInfluencerId()).orElse(null);
        User infUser = inf == null ? null : users.findById(inf.getUserId()).orElse(null);
        List<VideoView> vids = withVideos
                ? videos.findByHireRequestIdOrderByCreatedAtAsc(r.getId()).stream().map(this::videoView).toList()
                : List.of();
        return new HireRequestView(r.getId(), r.getOrderId(), r.getInfluencerId(),
                infUser == null ? null : infUser.getFullName(), inf == null ? null : inf.getCity(),
                o.getShopId(), shop == null ? null : shop.getShopName(), shop == null ? null : shop.getCity(),
                r.getVideoCount(), r.getRatePaise(), r.getExtraPaise(), r.getTravelPaise(),
                HiringRules.extraPayable(r), r.isOtherCity(), r.getBrief(), r.getStatus(), r.getRespondBy(),
                r.getPayBy(), r.getAcceptedAt(), r.getCompletedAt(), r.getDisputeNote(), r.getCancelReason(),
                r.getReassignedFromId(), r.getCreatedAt(), vids);
    }

    public List<HireRequestView> requestViews(List<HireRequest> list, boolean withVideos) {
        return list.stream().map(r -> requestView(r, withVideos)).toList();
    }

    public UUID shopUserId(PlanOrder o) {
        return shops.findById(o.getShopId()).map(ShopProfile::getUserId).orElse(null);
    }
}