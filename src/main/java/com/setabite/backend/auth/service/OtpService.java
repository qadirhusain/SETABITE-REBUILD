package com.setabite.backend.auth.service;

import com.setabite.backend.auth.entity.EmailOtp;
import com.setabite.backend.auth.enums.OtpPurpose;
import com.setabite.backend.auth.repository.EmailOtpRepository;
import com.setabite.backend.common.exception.ApiException;
import com.setabite.backend.mail.EmailService;
import com.setabite.backend.user.entity.User;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

@Service
@RequiredArgsConstructor
public class OtpService {

    public static final int VALID_MINUTES = 10;

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int MAX_ATTEMPTS = 5;
    private static final int RESEND_COOLDOWN_SECONDS = 60;
    private static final String GENERIC_RESET_ERROR = "OTP galat ya expire ho gaya";

    private final EmailOtpRepository otpRepository;
    private final PasswordEncoder passwordEncoder;
    private final EmailService emailService;

    // ---------- email verification (register / resend) ----------

    @Transactional
    public void issueAndSend(User user) {
        String otp = issue(user, OtpPurpose.EMAIL_VERIFICATION);
        emailService.sendOtp(user.getEmail(), user.getFullName(), otp, VALID_MINUTES);
    }

    @Transactional(readOnly = true)
    public void assertCanResend(User user) {
        long wait = remainingCooldownSeconds(user, OtpPurpose.EMAIL_VERIFICATION);
        if (wait > 0) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "Naya OTP " + wait + " second baad mangao");
        }
    }

    /** Verification OTP check karke use consume (delete) bhi kar deta hai. */
    @Transactional(noRollbackFor = ApiException.class)
    public void verify(User user, String otp) {
        verify(user, OtpPurpose.EMAIL_VERIFICATION, otp);
        discard(user, OtpPurpose.EMAIL_VERIFICATION);
    }

    // ---------- password reset ----------

    /** OTP banata hai aur plain OTP wapas deta hai. Mail bhejna caller ka kaam hai (background mein). */
    @Transactional
    public String issueForPasswordReset(User user) {
        return issue(user, OtpPurpose.PASSWORD_RESET);
    }

    @Transactional(readOnly = true)
    public boolean isInCooldown(User user, OtpPurpose purpose) {
        return remainingCooldownSeconds(user, purpose) > 0;
    }

    // ---------- common ----------

    /**
     * OTP check karta hai aur galat hone par attempts badhata hai, par row delete NAHI karta.
     * Caller baaki validation ke baad discard() kare, taaki beech mein fail hone par OTP na jale.
     * noRollbackFor zaroori hai: warna exception aate hi attempts ka +1 bhi rollback ho jayega.
     */
    @Transactional(noRollbackFor = ApiException.class)
    public void verify(User user, OtpPurpose purpose, String otp) {
        EmailOtp entity = otpRepository.findForUpdateByUserIdAndPurpose(user.getId(), purpose)
                .orElseThrow(() -> failure(purpose, HttpStatus.BAD_REQUEST,
                        "OTP nahi mila, naya OTP mangao"));

        if (entity.getExpiresAt().isBefore(Instant.now())) {
            throw failure(purpose, HttpStatus.BAD_REQUEST, "OTP expire ho gaya, naya OTP mangao");
        }
        if (entity.getAttempts() >= MAX_ATTEMPTS) {
            throw failure(purpose, HttpStatus.TOO_MANY_REQUESTS,
                    "Bahut zyada galat attempts hue, naya OTP mangao");
        }
        if (!passwordEncoder.matches(otp, entity.getOtpHash())) {
            entity.setAttempts(entity.getAttempts() + 1);
            otpRepository.save(entity);
            int left = MAX_ATTEMPTS - entity.getAttempts();
            throw failure(purpose, HttpStatus.BAD_REQUEST, left > 0
                    ? "OTP galat hai, " + left + " attempt bache"
                    : "OTP galat hai, attempts khatam. Naya OTP mangao");
        }
    }

    /** Is purpose ka OTP delete (consume ya invalidate). Na ho toh kuch nahi hota. */
    @Transactional
    public void discard(User user, OtpPurpose purpose) {
        otpRepository.findByUserIdAndPurpose(user.getId(), purpose).ifPresent(otpRepository::delete);
    }

    private String issue(User user, OtpPurpose purpose) {
        String otp = String.format("%06d", RANDOM.nextInt(1_000_000));

        // delete+insert ki jagah update: unique(user_id, purpose) ke saath flush-order ka bug nahi aata
        EmailOtp entity = otpRepository.findByUserIdAndPurpose(user.getId(), purpose)
                .orElseGet(EmailOtp::new);
        entity.setUserId(user.getId());
        entity.setPurpose(purpose);
        entity.setOtpHash(passwordEncoder.encode(otp));
        entity.setExpiresAt(Instant.now().plus(VALID_MINUTES, ChronoUnit.MINUTES));
        entity.setAttempts(0);
        otpRepository.save(entity);
        return otp;
    }

    // bheje jaane ka time = expires_at - VALID_MINUTES, isliye extra column nahi chahiye
    private long remainingCooldownSeconds(User user, OtpPurpose purpose) {
        return otpRepository.findByUserIdAndPurpose(user.getId(), purpose)
                .map(otp -> {
                    Instant sentAt = otp.getExpiresAt().minus(VALID_MINUTES, ChronoUnit.MINUTES);
                    long waited = Duration.between(sentAt, Instant.now()).getSeconds();
                    return Math.max(0L, RESEND_COOLDOWN_SECONDS - waited);
                })
                .orElse(0L);
    }

    private ApiException failure(OtpPurpose purpose, HttpStatus status, String detailedMessage) {
        if (purpose == OtpPurpose.PASSWORD_RESET) {
            // reset mein detail nahi: "attempts bache" se pata chal jata ki us email ka account hai
            return new ApiException(HttpStatus.BAD_REQUEST, "OTP_INVALID", GENERIC_RESET_ERROR);
        }
        return new ApiException(status, detailedMessage);
    }
}