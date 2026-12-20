package com.setabite.backend.shop.repository;

import com.setabite.backend.shop.entity.ShopProfile;
import com.setabite.backend.shop.enums.ShopStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface ShopProfileRepository extends JpaRepository<ShopProfile, UUID> {

    Optional<ShopProfile> findByUserId(UUID userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from ShopProfile s where s.userId = :userId")
    Optional<ShopProfile> findByUserIdForUpdate(@Param("userId") UUID userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from ShopProfile s where s.id = :id")
    Optional<ShopProfile> findByIdForUpdate(@Param("id") UUID id);

    @Modifying
    @Query(value = "insert into shop_profiles (id, user_id, state, city) "
            + "values (:id, :userId, cast(:state as varchar), cast(:city as varchar)) "
            + "on conflict (user_id) do nothing", nativeQuery = true)
    int insertIfAbsent(@Param("id") UUID id, @Param("userId") UUID userId,
                       @Param("state") String state, @Param("city") String city);

    Page<ShopProfile> findByStatus(ShopStatus status, Pageable pageable);

    @Modifying
    @Query("update ShopProfile s set s.rankScore = :score where s.id = :id and s.rankScore <> :score")
    int updateRankScore(@Param("id") UUID id, @Param("score") int score);

    long countByGstinAndIdNot(String gstin, UUID id);

    Page<ShopProfile> findByStatusOrderByIdAsc(ShopStatus status, Pageable pageable);
}