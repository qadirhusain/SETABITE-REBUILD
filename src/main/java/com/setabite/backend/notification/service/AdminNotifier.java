package com.setabite.backend.notification.service;

import com.setabite.backend.notification.enums.NotificationType;
import com.setabite.backend.user.enums.Role;
import com.setabite.backend.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class AdminNotifier {

    private final UserRepository users;
    private final NotificationService notifications;

    /** Saare active admins ko. dedupeKey mein admin id jud jaati hai; emailSubject null = sirf in-app. */
    @Transactional
    public void notifyAdmins(NotificationType type, String message, String link, String dedupeKey,
                             String emailSubject) {
        users.findByRole(Role.ADMIN).stream()
                .filter(a -> !a.isDisabled())
                .forEach(a -> notifications.notify(a.getId(), type, message, link,
                        dedupeKey == null ? null : dedupeKey + ":" + a.getId(), emailSubject));
    }
}