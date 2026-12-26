package com.setabite.backend.hiring.repository;

import com.setabite.backend.hiring.entity.HireRequest;
import com.setabite.backend.hiring.enums.HireStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface HireRequestRepository extends JpaRepository<HireRequest, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from HireRequest r where r.id = :id")
    Optional<HireRequest> findByIdForUpdate(@Param("id") UUID id);

    @Query("select coalesce(sum(r.videoCount), 0) from HireRequest r "
            + "where r.orderId = :orderId and r.status not in :dead")
    long sumReserved(@Param("orderId") UUID orderId, @Param("dead") Collection<HireStatus> dead);

    @Query("select coalesce(sum(r.videoCount), 0) from HireRequest r "
            + "where r.orderId = :orderId and r.influencerId = :influencerId and r.status not in :dead")
    long sumReservedForInfluencer(@Param("orderId") UUID orderId, @Param("influencerId") UUID influencerId,
                                  @Param("dead") Collection<HireStatus> dead);

    boolean existsByOrderIdAndInfluencerIdAndStatusIn(UUID orderId, UUID influencerId, Collection<HireStatus> statuses);

    long countByOrderIdAndStatusIn(UUID orderId, Collection<HireStatus> statuses);

    List<HireRequest> findByOrderIdOrderByCreatedAtDesc(UUID orderId);

    Page<HireRequest> findByInfluencerId(UUID influencerId, Pageable pageable);

    Page<HireRequest> findByInfluencerIdAndStatus(UUID influencerId, HireStatus status, Pageable pageable);

    List<HireRequest> findByInfluencerIdAndStatusIn(UUID influencerId, Collection<HireStatus> statuses);

    @Query("select r from HireRequest r join PlanOrder o on o.id = r.orderId where o.shopId = :shopId")
    Page<HireRequest> findByShop(@Param("shopId") UUID shopId, Pageable pageable);

    @Query("select r from HireRequest r join PlanOrder o on o.id = r.orderId "
            + "where o.shopId = :shopId and r.status = :status")
    Page<HireRequest> findByShopAndStatus(@Param("shopId") UUID shopId, @Param("status") HireStatus status,
                                          Pageable pageable);

    Page<HireRequest> findByStatus(HireStatus status, Pageable pageable);

    Page<HireRequest> findByStatusAndOtherCityTrueAndTravelPaiseIsNull(HireStatus status, Pageable pageable);

    @Query("select r.id from HireRequest r join PlanOrder o on o.id = r.orderId "
            + "where o.shopId = :shopId and r.status in :statuses")
    List<UUID> findIdsByShopAndStatuses(@Param("shopId") UUID shopId, @Param("statuses") Collection<HireStatus> statuses);

    @Query("select r.id from HireRequest r where r.status = :status and r.respondBy < :now order by r.respondBy")
    List<UUID> findIdsRespondOverdue(@Param("status") HireStatus status, @Param("now") Instant now, Pageable pageable);

    @Query("select r.id from HireRequest r where r.status = :status and r.payBy is not null "
            + "and r.payBy < :now order by r.payBy")
    List<UUID> findIdsPayOverdue(@Param("status") HireStatus status, @Param("now") Instant now, Pageable pageable);

    @Query("select r from HireRequest r where r.status = :status and r.respondBy > :now and r.respondBy <= :until")
    List<HireRequest> findRespondDueBetween(@Param("status") HireStatus status, @Param("now") Instant now,
                                            @Param("until") Instant until, Pageable pageable);

    @Query("select r.id from HireRequest r where r.orderId = :orderId and r.status in :statuses")
    List<UUID> findIdsByOrderAndStatuses(@Param("orderId") UUID orderId,
                                         @Param("statuses") Collection<HireStatus> statuses);

    @Query("select r.id from HireRequest r where r.status = :status and r.otherCity = true "
            + "and r.travelPaise is null and r.acceptedAt < :before order by r.acceptedAt")
    List<UUID> findIdsTravelPending(@Param("status") HireStatus status, @Param("before") Instant before,
                                    Pageable pageable);
}