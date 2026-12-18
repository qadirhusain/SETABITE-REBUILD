package com.setabite.backend.notification.service;

import com.setabite.backend.common.dto.MessageResponse;
import com.setabite.backend.common.dto.PageResponse;
import com.setabite.backend.common.exception.ApiException;
import com.setabite.backend.mail.EmailService;
import com.setabite.backend.notification.dto.NotificationResponse;
import com.setabite.backend.notification.entity.Notification;
import com.setabite.backend.notification.enums.NotificationType;
import com.setabite.backend.notification.repository.NotificationRepository;
import com.setabite.backend.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Instant;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class NotificationService {

    private final NotificationRepository repository;
    private final UserRepository userRepository;
    private final EmailService emailService;

    /**
     * In-app notification caller ke transaction ke saath save hota hai. Email (emailSubject null nahi ho toh)
     * commit ke BAAD background mein jaati hai: email fail ho toh asli kaam nahi rukta.
     * dedupeKey null ho sakta hai; same key dobara aaye toh skip hoti hai.
     */
    @Transactional
    public void notify(UUID userId, NotificationType type, String message, String link,
                       String dedupeKey, String emailSubject) {
        String text = message.length() > 500 ? message.substring(0, 500) : message;
        int inserted = repository.insertIfNew(UUID.randomUUID(), userId, type.name(), text, link, dedupeKey);
        if (inserted == 0 || emailSubject == null) {
            return;
        }
        userRepository.findById(userId).ifPresent(u -> afterCommit(
                () -> emailService.sendNotification(u.getEmail(), u.getFullName(), emailSubject, text)));
    }

    @Transactional(readOnly = true)
    public PageResponse<NotificationResponse> list(UUID userId, boolean unreadOnly, int page, int size) {
        PageRequest pageable = PageRequest.of(Math.max(page, 0), Math.clamp(size, 1, 50));
        Page<Notification> result = unreadOnly
                ? repository.findByUserIdAndReadAtIsNullOrderByCreatedAtDesc(userId, pageable)
                : repository.findByUserIdOrderByCreatedAtDesc(userId, pageable);
        return PageResponse.of(result, result.getContent().stream().map(NotificationResponse::of).toList());
    }

    @Transactional(readOnly = true)
    public long unreadCount(UUID userId) {
        return repository.countByUserIdAndReadAtIsNull(userId);
    }

    @Transactional
    public MessageResponse markRead(UUID userId, UUID id) {
        Notification n = repository.findByIdAndUserId(id, userId)       // doosre ki notification 404
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOTIFICATION_NOT_FOUND",
                        "Notification nahi mili"));
        if (n.getReadAt() == null) {
            n.setReadAt(Instant.now());
        }
        return new MessageResponse("Read mark ho gaya");
    }

    @Transactional
    public MessageResponse markAllRead(UUID userId) {
        repository.markAllRead(userId, Instant.now());
        return new MessageResponse("Sab notifications read mark ho gayi");
    }

    private void afterCommit(Runnable task) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            task.run();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                task.run();
            }
        });
    }
}