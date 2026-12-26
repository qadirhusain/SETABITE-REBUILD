package com.setabite.backend.contact.repository;

import com.setabite.backend.contact.entity.ContactMessage;
import com.setabite.backend.contact.enums.ContactCategory;
import com.setabite.backend.contact.enums.ContactStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.UUID;

public interface ContactMessageRepository extends JpaRepository<ContactMessage, UUID> {

    long countByPhoneAndCreatedAtAfter(String phone, Instant since);

    boolean existsByPhoneAndMessageAndCreatedAtAfter(String phone, String message, Instant since);

    long countByStatus(ContactStatus status);

    Page<ContactMessage> findByStatus(ContactStatus status, Pageable pageable);

    Page<ContactMessage> findByCategory(ContactCategory category, Pageable pageable);

    Page<ContactMessage> findByStatusAndCategory(ContactStatus status, ContactCategory category, Pageable pageable);

    @Modifying
    @Query("delete from ContactMessage c where c.userId = :userId")
    int deleteByUser(@Param("userId") UUID userId);
}