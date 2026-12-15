package com.setabite.backend.auth.service;

import com.setabite.backend.auth.entity.RefreshToken;
import com.setabite.backend.auth.repository.RefreshTokenRepository;
import com.setabite.backend.common.exception.ApiException;
import com.setabite.backend.config.AppProperties;
import com.setabite.backend.user.entity.User;
import com.setabite.backend.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class RefreshTokenService {

    private static final SecureRandom RANDOM = new SecureRandom();
    // do parallel refresh (2 tabs / double call) ko "token chori" na samjhein
    private static final long REUSE_GRACE_SECONDS = 10;

    private final RefreshTokenRepository repository;
    private final UserRepository userRepository;
    private final AppProperties props;

    public record Rotation(User user, String refreshToken) {
    }

    private record Issued(String raw, UUID id) {
    }

    /** Naya login = naya session (family). Raw token sirf cookie mein jaata hai, DB mein hash. */
    @Transactional
    public String createForLogin(User user) {
        return issue(user.getId(), UUID.randomUUID()).raw();
    }

    // noRollbackFor: reuse pakadne par family revoke save rehna chahiye, exception ke baad bhi
    @Transactional(noRollbackFor = ApiException.class)
    public Rotation rotate(String rawToken) {
        RefreshToken current = repository.findForUpdateByTokenHash(sha256(rawToken))
                .orElseThrow(this::invalid);
        Instant now = Instant.now();

        if (current.getRevokedAt() != null) {
            boolean raceWithinGrace = current.getReplacedById() != null
                    && Duration.between(current.getRevokedAt(), now).getSeconds() <= REUSE_GRACE_SECONDS;
            if (!raceWithinGrace) {
                repository.revokeFamily(current.getFamilyId(), now);   // reuse detect: poora session band
            }
            throw invalid();
        }
        if (current.getExpiresAt().isBefore(now)) {
            throw invalid();
        }

        User user = userRepository.findById(current.getUserId()).orElseThrow(this::invalid);
        if (!user.isEmailVerified() || user.isDisabled()) {
            throw invalid();
        }

        Issued next = issue(user.getId(), current.getFamilyId());
        current.setRevokedAt(now);
        current.setReplacedById(next.id());
        return new Rotation(user, next.raw());
    }

    /** Logout: sirf is device/session ka poora family revoke. */
    @Transactional
    public void revokeFamilyOf(String rawToken) {
        repository.findByTokenHash(sha256(rawToken))
                .ifPresent(t -> repository.revokeFamily(t.getFamilyId(), Instant.now()));
    }

    /** Logout all devices. */
    @Transactional
    public void revokeAllForUser(UUID userId) {
        repository.revokeAllByUser(userId, Instant.now());
    }

    private Issued issue(UUID userId, UUID familyId) {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String raw = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);

        RefreshToken token = new RefreshToken();
        token.setUserId(userId);
        token.setFamilyId(familyId);
        token.setTokenHash(sha256(raw));
        token.setExpiresAt(Instant.now().plus(props.getJwt().getRefreshExpiryDays(), ChronoUnit.DAYS));
        repository.save(token);
        return new Issued(raw, token.getId());
    }

    private ApiException invalid() {
        return new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_REFRESH_TOKEN",
                "Session expire ho gaya, dobara login karo");
    }

    private static String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}