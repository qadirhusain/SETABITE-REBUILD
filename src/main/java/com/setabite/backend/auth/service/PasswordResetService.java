package com.setabite.backend.auth.service;

import com.setabite.backend.auth.dto.ForgotPasswordRequest;
import com.setabite.backend.auth.dto.ResetPasswordRequest;
import com.setabite.backend.auth.enums.OtpPurpose;
import com.setabite.backend.common.dto.MessageResponse;
import com.setabite.backend.common.exception.ApiException;
import com.setabite.backend.mail.EmailService;
import com.setabite.backend.user.entity.User;
import com.setabite.backend.user.repository.UserRepository;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

@Service
@RequiredArgsConstructor
public class PasswordResetService {

    // account ho ya na ho, response hamesha yahi: email enumeration nahi
    private static final MessageResponse GENERIC = new MessageResponse(
            "Agar yeh email registered hai toh password reset OTP bhej diya gaya hai.");

    private final UserRepository userRepository;
    private final OtpService otpService;
    private final OtpRequestLimiter limiter;
    private final PasswordEncoder passwordEncoder;
    private final RefreshTokenService refreshTokenService;
    private final EmailService emailService;

    private String dummyHash;

    @PostConstruct
    void init() {
        dummyHash = passwordEncoder.encode("dummy-password-for-timing");
    }

    @Transactional
    public MessageResponse forgotPassword(ForgotPasswordRequest request) {
        String email = normalize(request.getEmail());
        User user = userRepository.findByEmail(email).orElse(null);

        if (user == null || user.isDisabled()) {
            passwordEncoder.encode("dummy-otp");   // timing barabar: asli user par OTP hash hota hai
            return GENERIC;
        }

        // cooldown ya ghante ki limit: chupchap mail nahi bhejte, response wahi generic
        if (otpService.isInCooldown(user, OtpPurpose.PASSWORD_RESET) || !limiter.tryAcquire(user.getId())) {
            return GENERIC;
        }

        String otp = otpService.issueForPasswordReset(user);
        emailService.sendPasswordResetOtp(user.getEmail(), user.getFullName(), otp, OtpService.VALID_MINUTES);
        return GENERIC;
    }

    // noRollbackFor: galat OTP ke attempts save rehne chahiye
    @Transactional(noRollbackFor = ApiException.class)
    public MessageResponse resetPassword(ResetPasswordRequest request) {
        String email = normalize(request.getEmail());
        User user = userRepository.findByEmail(email).orElse(null);

        if (user == null || user.isDisabled()) {
            passwordEncoder.matches(request.getOtp(), dummyHash);   // timing barabar
            throw invalidOtp();
        }

        // 1) OTP check (galat par attempts +1, sab errors ek jaise). Abhi consume nahi hota
        otpService.verify(user, OtpPurpose.PASSWORD_RESET, request.getOtp());

        // 2) OTP ke BAAD hi same-password check: warna bina OTP ke password ka andaaza lag sakta tha
        if (user.getPasswordHash() != null
                && passwordEncoder.matches(request.getNewPassword(), user.getPasswordHash())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PASSWORD_SAME_AS_OLD",
                    "Naya password purane jaisa nahi ho sakta");
        }

        // 3) sab theek: password badlo, OTP consume
        boolean wasUnverified = !user.isEmailVerified();
        user.setPasswordHash(passwordEncoder.encode(request.getNewPassword()));
        if (wasUnverified) {
            user.setEmailVerified(true);   // OTP usi inbox mein aaya tha, isliye ownership proven
            otpService.discard(user, OtpPurpose.EMAIL_VERIFICATION);
        }
        otpService.discard(user, OtpPurpose.PASSWORD_RESET);

        String to = user.getEmail();
        String name = user.getFullName();

        // sabse last: yeh bulk update hai, pehle pending changes flush karke persistence context clear karta hai
        refreshTokenService.revokeAllForUser(user.getId());

        emailService.sendPasswordChangedNotice(to, name);
        return new MessageResponse("Password badal gaya. Ab naye password se login karo.");
    }

    private ApiException invalidOtp() {
        return new ApiException(HttpStatus.BAD_REQUEST, "OTP_INVALID", "OTP galat ya expire ho gaya");
    }

    private String normalize(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}