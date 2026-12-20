package com.setabite.backend.shop.repository;

import com.setabite.backend.shop.entity.ShopPhoto;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ShopPhotoRepository extends JpaRepository<ShopPhoto, UUID> {

    List<ShopPhoto> findByShopIdOrderBySortOrderAscCreatedAtAsc(UUID shopId);

    long countByShopId(UUID shopId);

    long countByShopIdAndBoardTrue(UUID shopId);

    boolean existsByShopIdAndContentHash(UUID shopId, String contentHash);

    Optional<ShopPhoto> findByIdAndShopId(UUID id, UUID shopId);

    Optional<ShopPhoto> findByShopIdAndBoardTrue(UUID shopId);

    @Query("select coalesce(max(p.sortOrder), -1) from ShopPhoto p where p.shopId = :shopId")
    int maxSortOrder(@Param("shopId") UUID shopId);
}