package com.setabite.backend.payment.repository;

import com.setabite.backend.payment.entity.Refund;
import com.setabite.backend.payment.enums.RefundStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.*;

public interface RefundRepository extends JpaRepository<Refund, UUID> {

    boolean existsByDedupeKey(String dedupeKey);

    Optional<Refund> findByRazorpayRefundId(String razorpayRefundId);

    @Query("select r.id from Refund r where r.status = :status order by r.createdAt")
    List<UUID> findIdsByStatus(@Param("status") RefundStatus status);

    @Query("select coalesce(sum(r.amountPaise), 0) from Refund r where r.paymentId = :paymentId "
            + "and r.razorpayPaymentId = :rzpPaymentId and r.status = :status")
    long sumAmount(@Param("paymentId") UUID paymentId, @Param("rzpPaymentId") String rzpPaymentId,
                   @Param("status") RefundStatus status);

    List<Refund> findByPaymentIdOrderByCreatedAtAsc(UUID paymentId);

    Page<Refund> findByStatus(RefundStatus status, Pageable pageable);

    boolean existsByPaymentIdAndStatus(UUID paymentId, RefundStatus status);

    boolean existsByRazorpayPaymentIdAndStatus(String razorpayPaymentId, RefundStatus status);

    @Query("select count(r) from Refund r join Payment p on p.id = r.paymentId "
            + "where p.userId = :userId and r.status in :statuses")
    long countUnsettledForUser(@Param("userId") UUID userId, @Param("statuses") Collection<RefundStatus> statuses);
}