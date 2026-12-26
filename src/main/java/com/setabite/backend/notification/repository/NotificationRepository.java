package com.setabite.backend.notification.repository;

import com.setabite.backend.notification.entity.Notification;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface NotificationRepository extends JpaRepository<Notification, UUID> {

    Page<Notification> findByUserIdOrderByCreatedAtDesc(UUID userId, Pageable pageable);

    Page<Notification> findByUserIdAndReadAtIsNullOrderByCreatedAtDesc(UUID userId, Pageable pageable);

    long countByUserIdAndReadAtIsNull(UUID userId);

    Optional<Notification> findByIdAndUserId(UUID id, UUID userId);

    @Modifying
    @Query("update Notification n set n.readAt = :now where n.userId = :userId and n.readAt is null")
    int markAllRead(@Param("userId") UUID userId, @Param("now") Instant now);

    // dedupe_key pehle se ho toh chupchaap skip (exception nahi, isliye caller ka transaction safe rehta hai)
    @Modifying
    @Query(value = "insert into notifications (id, user_id, type, message, link, dedupe_key) "
            + "values (:id, :userId, :type, :message, cast(:link as varchar), cast(:dedupeKey as varchar)) "
            + "on conflict (dedupe_key) do nothing", nativeQuery = true)
    int insertIfNew(@Param("id") UUID id, @Param("userId") UUID userId, @Param("type") String type,
                    @Param("message") String message, @Param("link") String link,
                    @Param("dedupeKey") String dedupeKey);

    @Modifying
    @Query("delete from Notification n where n.userId = :userId")
    int deleteByUser(@Param("userId") UUID userId);
}