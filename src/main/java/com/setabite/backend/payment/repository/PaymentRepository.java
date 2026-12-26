package com.setabite.backend.payment.repository;

import com.setabite.backend.payment.entity.Payment;
import com.setabite.backend.payment.enums.PaymentStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PaymentRepository extends JpaRepository<Payment, UUID> {

    Optional<Payment> findByRazorpayOrderId(String razorpayOrderId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Payment p where p.razorpayOrderId = :rid")
    Optional<Payment> lockByRazorpayOrderId(@Param("rid") String razorpayOrderId);

    Optional<Payment> findFirstByPlanOrderIdAndStatusIn(UUID planOrderId, Collection<PaymentStatus> statuses);

    Optional<Payment> findFirstByHireRequestIdAndStatusIn(UUID hireRequestId, Collection<PaymentStatus> statuses);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Payment p where p.id = :id")
    Optional<Payment> findByIdForUpdate(@Param("id") UUID id);

    @Query("select p.razorpayOrderId from Payment p where p.status in :statuses "
            + "and p.razorpayPaymentId is null and p.createdAt > :since")
    List<String> findUnpaidRazorpayOrders(@Param("statuses") Collection<PaymentStatus> statuses,
                                          @Param("since") Instant since);

    Page<Payment> findByUserId(UUID userId, Pageable pageable);

    Page<Payment> findByStatus(PaymentStatus status, Pageable pageable);

    Optional<Payment> findByRazorpayPaymentId(String razorpayPaymentId);

    List<Payment> findByPlanOrderId(UUID planOrderId);

    List<Payment> findByHireRequestId(UUID hireRequestId);

    boolean existsByPlanOrderIdAndDisputedAtIsNotNull(UUID planOrderId);

    boolean existsByHireRequestIdAndDisputedAtIsNotNull(UUID hireRequestId);

    @Query("select count(p) > 0 from Payment p where p.planOrderId = :id and p.refundedPaise > 0 "
            + "and exists (select 1 from Invoice i where i.paymentId = p.id)")
    boolean planWasRefunded(@Param("id") UUID planOrderId);

    @Query("select p.id from Payment p where p.createdAt > :since order by p.lastCheckedAt asc nulls first")
    List<UUID> findIdsToCheck(@Param("since") Instant since, Pageable pageable);

    @Modifying
    @Transactional
    @Query("update Payment p set p.lastCheckedAt = :now where p.id = :id")
    void touch(@Param("id") UUID id, @Param("now") Instant now);

    boolean existsByUserIdAndDisputedAtIsNotNull(UUID userId);
}