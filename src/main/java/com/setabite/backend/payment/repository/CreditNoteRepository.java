package com.setabite.backend.payment.repository;

import com.setabite.backend.payment.entity.CreditNote;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface CreditNoteRepository extends JpaRepository<CreditNote, UUID> {

    boolean existsByRefundId(UUID refundId);

    List<CreditNote> findByPaymentIdOrderByCreatedAtAsc(UUID paymentId);
}