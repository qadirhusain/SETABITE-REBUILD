package com.setabite.backend.hiring.repository;

import com.setabite.backend.hiring.entity.PlanOrder;
import com.setabite.backend.hiring.enums.OrderStatus;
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

public interface PlanOrderRepository extends JpaRepository<PlanOrder, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from PlanOrder o where o.id = :id")
    Optional<PlanOrder> findByIdForUpdate(@Param("id") UUID id);

    Page<PlanOrder> findByShopId(UUID shopId, Pageable pageable);

    Page<PlanOrder> findByStatus(OrderStatus status, Pageable pageable);

    Optional<PlanOrder> findByShopIdAndPlanIdAndStatus(UUID shopId, UUID planId, OrderStatus status);

    @Query("select o.id from PlanOrder o where o.status = :status and o.expiresAt < :now order by o.expiresAt")
    List<UUID> findIdsExpiredBefore(@Param("status") OrderStatus status, @Param("now") Instant now, Pageable pageable);

    @Query("select o from PlanOrder o where o.status = :status and o.expiresAt > :now and o.expiresAt <= :until")
    List<PlanOrder> findExpiringBetween(@Param("status") OrderStatus status, @Param("now") Instant now,
                                        @Param("until") Instant until, Pageable pageable);

    @Query("select o.id from PlanOrder o where o.status = :status and o.createdAt < :before order by o.createdAt")
    List<UUID> findStale(@Param("status") OrderStatus status, @Param("before") Instant before, Pageable pageable);

    List<PlanOrder> findByShopIdAndStatusIn(UUID shopId, Collection<OrderStatus> statuses);
}