package com.setabite.backend.admin.service;

import com.setabite.backend.audit.service.AuditService;
import com.setabite.backend.auth.service.RefreshTokenService;
import com.setabite.backend.common.dto.MessageResponse;
import com.setabite.backend.common.exception.ApiException;
import com.setabite.backend.hiring.service.HireRequestService;
import com.setabite.backend.security.UserStatusService;
import com.setabite.backend.user.enums.Role;
import com.setabite.backend.user.entity.User;
import com.setabite.backend.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AdminUserService {

    private final UserRepository userRepository;
    private final RefreshTokenService refreshTokenService;
    private final UserStatusService userStatusService;
    private final AuditService audit;
    private final HireRequestService hireRequests;

    @Transactional
    public MessageResponse disable(UUID adminId, UUID targetId, String reason) {
        if (adminId.equals(targetId)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "CANNOT_DISABLE_SELF",
                    "Aap apna account disable nahi kar sakte");
        }
        User user = find(targetId);
        if (user.getRole() == Role.ADMIN) {
            throw new ApiException(HttpStatus.FORBIDDEN, "CANNOT_DISABLE_ADMIN",
                    "Admin account disable nahi kiya ja sakta");
        }
        if (user.isDisabled()) {
            throw new ApiException(HttpStatus.CONFLICT, "ALREADY_DISABLED", "Account pehle se disabled hai");
        }

        user.setDisabledAt(Instant.now());
        user.setDisabledBy(adminId);
        user.setDisabledReason(reason.trim());

        audit.log(adminId, "USER_DISABLED", "USER", targetId, "enabled", "disabled, reason=" + reason.trim());
        hireRequests.onUserDisabled(targetId, user.getRole(), adminId);
        userStatusService.evictAfterCommit(targetId);       // purana access token turant band
        // sabse last: yeh bulk update hai, pehle pending changes flush karke persistence context clear karta hai
        refreshTokenService.revokeAllForUser(targetId);
        return new MessageResponse("Account disable ho gaya");
    }

    @Transactional
    public MessageResponse enable(UUID adminId, UUID targetId) {
        User user = find(targetId);
        if (user.getDeletedAt() != null) {
            throw new ApiException(HttpStatus.CONFLICT, "ACCOUNT_DELETED", "Delete hua account wapas nahi aata");
        }
        if (!user.isDisabled()) {
            throw new ApiException(HttpStatus.CONFLICT, "NOT_DISABLED", "Account disabled nahi hai");
        }

        user.setDisabledAt(null);
        user.setDisabledBy(null);
        user.setDisabledReason(null);

        audit.log(adminId, "USER_ENABLED", "USER", targetId, "disabled", "enabled");

        userStatusService.evictAfterCommit(targetId);
        return new MessageResponse("Account enable ho gaya. User ko dobara login karna padega.");
    }

    private User find(UUID id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "User nahi mila"));
    }
}