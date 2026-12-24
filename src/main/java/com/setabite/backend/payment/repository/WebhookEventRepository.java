package com.setabite.backend.payment.repository;

import com.setabite.backend.payment.entity.WebhookEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface WebhookEventRepository extends JpaRepository<WebhookEvent, UUID> {

    Optional<WebhookEvent> findByEventId(String eventId);

    @Modifying
    @Query(value = "insert into webhook_events (id, event_id, type, payload) "
            + "values (:id, :eventId, :type, :payload) on conflict (event_id) do nothing", nativeQuery = true)
    int insertIfNew(@Param("id") UUID id, @Param("eventId") String eventId,
                    @Param("type") String type, @Param("payload") String payload);

    @Query("select e.id from WebhookEvent e where e.processedAt is null and e.attempts < 10 "
            + "and e.createdAt < :before order by e.createdAt")
    List<UUID> findRetryable(@Param("before") Instant before);
}