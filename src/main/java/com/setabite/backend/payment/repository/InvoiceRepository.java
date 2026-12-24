package com.setabite.backend.payment.repository;

import com.setabite.backend.payment.entity.Invoice;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface InvoiceRepository extends JpaRepository<Invoice, UUID> {

    Optional<Invoice> findByPaymentId(UUID paymentId);

    List<Invoice> findByPaymentIdIn(Collection<UUID> paymentIds);
}