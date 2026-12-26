package com.setabite.backend.payment.repository;

import com.setabite.backend.payment.entity.Payout;
import com.setabite.backend.payment.enums.PayoutStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.Optional;
import java.util.UUID;

public interface PayoutRepository extends JpaRepository<Payout, UUID> {

    Optional<Payout> findByHireRequestId(UUID hireRequestId);

    boolean existsByUpiReference(String upiReference);

    Page<Payout> findByStatus(PayoutStatus status, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Payout p where p.id = :id")
    Optional<Payout> findByIdForUpdate(@Param("id") UUID id);

    @Modifying
    @Query("update Payout p set p.status = :to where p.status = :from and p.hireRequestId in "
            + "(select r.id from HireRequest r where r.orderId = :orderId)")
    int moveByOrder(@Param("orderId") UUID orderId, @Param("from") PayoutStatus from, @Param("to") PayoutStatus to);

    @Modifying
    @Query("update Payout p set p.status = :to where p.status = :from and p.hireRequestId = :requestId")
    int moveByRequest(@Param("requestId") UUID requestId, @Param("from") PayoutStatus from,
                      @Param("to") PayoutStatus to);

    boolean existsByInfluencerIdAndStatusIn(UUID influencerId, Collection<PayoutStatus> statuses);
}