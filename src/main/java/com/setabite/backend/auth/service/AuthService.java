package com.setabite.backend.auth.service;

import com.setabite.backend.auth.dto.*;
import com.setabite.backend.auth.enums.OtpPurpose;
import com.setabite.backend.common.dto.MessageResponse;
import com.setabite.backend.common.exception.ApiException;
import com.setabite.backend.location.entity.City;
import com.setabite.backend.location.service.CityService;
import com.setabite.backend.security.jwt.JwtService;
import com.setabite.backend.security.jwt.TokenBlacklistService;
import com.setabite.backend.user.dto.UserResponse;
import com.setabite.backend.user.enums.Role;
import com.setabite.backend.user.entity.User;
import com.setabite.backend.user.repository.UserRepository;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.modelmapper.ModelMapper;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AuthService {

    private static final int BCRYPT_MAX_BYTES = 72;

    private final LoginAttemptLimiter loginAttemptLimiter;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final ModelMapper modelMapper;
    private final OtpService otpService;
    private final JwtService jwtService;
    private final RefreshTokenService refreshTokenService;
    private final TokenBlacklistService tokenBlacklistService;
    private final CityService cityService;

    private String dummyHash;

    @PostConstruct
    void init() {
        // user na mile tab bhi bcrypt chalta hai, taaki response time se email ka pata na chale
        dummyHash = passwordEncoder.encode("dummy-password-for-timing");
    }

    // ---------- register / otp ----------

    @Transactional
    public RegisterResponse register(RegisterRequest request) {
        City city = cityService.requireActive(request.getState(), request.getCity());
        String email = normalize(request.getEmail());
        User user = userRepository.findByEmail(email).orElse(null);

        if (user != null) {
            // disabled account: overwrite nahi, aur disabled hone ka pata bhi nahi chalna chahiye
            if (user.isDisabled()) {
                throw new ApiException(HttpStatus.CONFLICT, "EMAIL_EXISTS",
                        "Yeh email pehle se registered hai");
            }
            if (user.isEmailVerified()) {
                if (user.getPasswordHash() == null) {
                    throw new ApiException(HttpStatus.CONFLICT, "EMAIL_EXISTS_GOOGLE",
                            "Yeh email pehle se registered hai. Google se login karo, ya Forgot password se password set karo");
                }
                throw new ApiException(HttpStatus.CONFLICT, "EMAIL_EXISTS",
                        "Yeh email pehle se registered hai");
            }
            // unverified account: overwrite hoga, par baar-baar overwrite/OTP spam na ho (60s cooldown)
            otpService.assertCanResend(user);
            otpService.discard(user, OtpPurpose.PASSWORD_RESET);   // purana reset OTP naye password par kaam na kare
        } else {
            user = new User();
        }

        modelMapper.map(request, user);                 // fullName, phone, city
        user.setEmail(email);
        user.setState(city.getState());
        user.setCity(city.getName());
        Instant now = Instant.now();
        user.setTermsAcceptedAt(now);
        user.setAdultConfirmedAt(now);
        user.setPasswordHash(passwordEncoder.encode(request.getPassword()));
        user.setRole(Role.valueOf(request.getRole().name()));
        user.setEmailVerified(false);
        user = userRepository.save(user);

        otpService.issueAndSend(user);                  // purana OTP replace + attempts reset

        return new RegisterResponse(
                "Registration ho gaya. Email par bheja gaya OTP verify karo.",
                modelMapper.map(user, UserResponse.class));
    }

    // noRollbackFor: galat OTP par attempts ka count save rehna chahiye
    @Transactional(noRollbackFor = ApiException.class)
    public AuthResult verifyOtp(VerifyOtpRequest request) {
        String email = normalize(request.getEmail());

        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "OTP_INVALID",
                        "OTP galat ya expire ho gaya"));

        // verified user ko bina OTP ke token kabhi nahi milna chahiye
        if (user.isEmailVerified()) {
            throw new ApiException(HttpStatus.CONFLICT, "ALREADY_VERIFIED",
                    "Email pehle se verified hai. Login karo.");
        }

        otpService.verify(user, request.getOtp());
        user.setEmailVerified(true);

        if (user.isDisabled()) {
            throw ApiException.accountDisabled();       // email verify ho gayi, par disabled user ko token nahi
        }
        return buildResult(user, refreshTokenService.createForLogin(user));   // auto-login
    }

    @Transactional
    public MessageResponse resendOtp(ResendOtpRequest request) {
        String email = normalize(request.getEmail());
        MessageResponse generic = new MessageResponse(
                "Agar yeh email registered aur unverified hai toh naya OTP bhej diya gaya hai.");

        User user = userRepository.findByEmail(email).orElse(null);
        if (user == null || user.isEmailVerified() || user.isDisabled()) {
            return generic;
        }

        otpService.assertCanResend(user);
        otpService.issueAndSend(user);
        return generic;
    }

    // ---------- login / refresh / logout ----------

    /** Session shuru: refresh token banata hai aur access token ke saath AuthResult deta hai. */
    @Transactional
    public AuthResult startSession(User user) {
        return buildResult(user, refreshTokenService.createForLogin(user));
    }

    @Transactional
    public AuthResult login(LoginRequest request, String ipKey) {
        String email = normalize(request.getEmail());

        // bcrypt aur DB se pehle: bahut galat attempts wale ko seedha rok do
        loginAttemptLimiter.assertAllowed(ipKey, email);

        User user = userRepository.findByEmail(email).orElse(null);

        // Google-only account: password hai hi nahi
        if (user != null && user.getPasswordHash() == null) {
            passwordEncoder.matches("x", dummyHash);   // timing barabar
            loginAttemptLimiter.recordFailure(ipKey, email);
            throw new ApiException(HttpStatus.UNAUTHORIZED, "GOOGLE_ACCOUNT",
                    "Yeh account Google se bana hai. Google se login karo, ya Forgot password se password set karo");
        }

        if (!passwordMatches(user, request.getPassword())) {
            loginAttemptLimiter.recordFailure(ipKey, email);   // unknown email bhi gina jaata hai
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS",
                    "Email ya password galat hai");
        }
        loginAttemptLimiter.reset(ipKey, email);

        // password sahi hone ke BAAD hi account ki state batate hain
        if (user.isDisabled()) {
            throw ApiException.accountDisabled();
        }
        if (!user.isEmailVerified()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "EMAIL_NOT_VERIFIED",
                    "Email verify nahi hui. Pehle OTP verify karo.");
        }

        return startSession(user);
    }

    // noRollbackFor: reuse detect hone par family revoke commit hona chahiye
    @Transactional(noRollbackFor = ApiException.class)
    public AuthResult refresh(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_REFRESH_TOKEN",
                    "Session expire ho gaya, dobara login karo");
        }
        RefreshTokenService.Rotation rotation = refreshTokenService.rotate(rawRefreshToken);
        return buildResult(rotation.user(), rotation.refreshToken());
    }

    @Transactional
    public void logout(String rawRefreshToken, String accessToken) {
        if (rawRefreshToken != null && !rawRefreshToken.isBlank()) {
            refreshTokenService.revokeFamilyOf(rawRefreshToken);
        }
        blacklistAccessToken(accessToken);
    }

    @Transactional
    public void logoutAll(UUID userId, String accessToken) {
        refreshTokenService.revokeAllForUser(userId);
        blacklistAccessToken(accessToken);
    }

    // ---------- helpers ----------

    private boolean passwordMatches(User user, String rawPassword) {
        boolean hasHash = user != null && user.getPasswordHash() != null;
        String hash = hasHash ? user.getPasswordHash() : dummyHash;

        // bcrypt 72 bytes se zyada accept nahi karta: aisa password kisi hash se match ho hi nahi sakta
        if (rawPassword.getBytes(StandardCharsets.UTF_8).length > BCRYPT_MAX_BYTES) {
            passwordEncoder.matches("x", hash);
            return false;
        }
        boolean matches = passwordEncoder.matches(rawPassword, hash);
        return matches && hasHash;
    }

    private AuthResult buildResult(User user, String refreshToken) {
        AuthResponse body = new AuthResponse(
                jwtService.generateAccessToken(user),
                "Bearer",
                jwtService.getAccessExpirySeconds(),
                modelMapper.map(user, UserResponse.class));
        return new AuthResult(body, refreshToken);
    }

    private void blacklistAccessToken(String accessToken) {
        if (accessToken == null) {
            return;
        }
        try {
            Claims claims = jwtService.parse(accessToken);
            tokenBlacklistService.blacklist(claims.getId());
        } catch (JwtException | IllegalArgumentException ignored) {
            // token pehle hi invalid/expired hai, blacklist ki zaroorat nahi
        }
    }

    private String normalize(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}