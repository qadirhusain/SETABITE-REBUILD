package com.setabite.backend.shop.repository;

import com.setabite.backend.shop.entity.ShopReviewHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ShopReviewHistoryRepository extends JpaRepository<ShopReviewHistory, UUID> {

    List<ShopReviewHistory> findByShopIdOrderByCreatedAtDesc(UUID shopId);
}