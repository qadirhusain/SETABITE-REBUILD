package com.setabite.backend.auth.service;

import com.setabite.backend.auth.dto.AuthResult;
import com.setabite.backend.auth.dto.GoogleLoginRequest;
import com.setabite.backend.auth.dto.GoogleSignupRequest;
import com.setabite.backend.auth.enums.OtpPurpose;
import com.setabite.backend.auth.google.GoogleIdTokenService;
import com.setabite.backend.auth.google.GoogleIdentity;
import com.setabite.backend.common.exception.ApiException;
import com.setabite.backend.user.entity.User;
import com.setabite.backend.user.enums.Role;
import com.setabite.backend.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class GoogleAuthService {

    private final GoogleIdTokenService googleIdTokenService;
    private final UserRepository userRepository;
    private final AuthService authService;
    private final OtpService otpService;

    /** Login sirf login hai: naya user ho toh account NAHI banta, ACCOUNT_NOT_FOUND milta hai. */
    @Transactional
    public AuthResult login(GoogleLoginRequest request) {
        GoogleIdentity identity = googleIdTokenService.verify(request.getIdToken());

        // 1) sub se dhundo (asli pehchan), 2) nahi mila toh email se (password account link karne ke liye)
        User user = userRepository.findByGoogleSub(identity.sub()).orElse(null);
        boolean needsLink = false;

        if (user == null) {
            user = userRepository.findByEmail(identity.email()).orElse(null);
            if (user == null) {
                throw new ApiException(HttpStatus.NOT_FOUND, "ACCOUNT_NOT_FOUND",
                        "Is Google account se koi account nahi mila. Pehle signup karo.");
            }
            needsLink = true;
        }

        // admin kabhi Google se nahi: link karne se PEHLE check
        if (user.getRole() == Role.ADMIN) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ADMIN_GOOGLE_NOT_ALLOWED",
                    "Admin account Google se login nahi kar sakta");
        }

        // TODO (admin step): disabled user ho toh yahin block
        if (user.isDisabled()) {
            throw ApiException.accountDisabled();   // link karne se pehle: disabled account link nahi hota
        }

        if (needsLink) {
            link(user, identity);
        }
        return authService.startSession(user);
    }

    /** Signup sirf naye user ke liye: email ya sub pehle se kisi account mein ho toh 409. */
    @Transactional
    public AuthResult signup(GoogleSignupRequest request) {
        GoogleIdentity identity = googleIdTokenService.verify(request.getIdToken());

        User existing = userRepository.findByGoogleSub(identity.sub())
                .or(() -> userRepository.findByEmail(identity.email()))
                .orElse(null);
        if (existing != null) {
            // role badalne ka koi raasta nahi: 1 email = 1 account = 1 role
            throw new ApiException(HttpStatus.CONFLICT, "ALREADY_REGISTERED",
                    "Is email se aap pehle se " + roleLabel(existing.getRole())
                            + " ke roop mein registered ho. Login karo.");
        }

        User user = new User();
        user.setFullName(displayName(identity));
        user.setEmail(identity.email());
        user.setPhone(request.getPhone());
        user.setCity(request.getCity().trim());
        user.setRole(Role.valueOf(request.getRole().name()));
        user.setGoogleSub(identity.sub());
        user.setEmailVerified(true);           // Google ne email verify kar di, OTP nahi chahiye
        user = userRepository.saveAndFlush(user);   // double-click par unique violation yahin pakda jayega (409)

        return authService.startSession(user);
    }

    private void link(User user, GoogleIdentity identity) {
        if (user.getGoogleSub() != null) {
            // is email ke account par koi AUR Google account pehle se linked hai
            throw new ApiException(HttpStatus.CONFLICT, "GOOGLE_ACCOUNT_MISMATCH",
                    "Is email se ek alag Google account link hai");
        }
        if (!user.isEmailVerified()) {
            // Google ne email ka ownership prove kar diya. Kisi ne pehle se yeh email password ke saath
            // register kar rakhi ho toh uska password hata do, warna woh ab bhi andar aa sakta hai
            user.setPasswordHash(null);
            user.setEmailVerified(true);
            otpService.discard(user, OtpPurpose.EMAIL_VERIFICATION);
            otpService.discard(user, OtpPurpose.PASSWORD_RESET);
        }
        user.setGoogleSub(identity.sub());
    }

    private String displayName(GoogleIdentity identity) {
        String name = identity.name();
        if (name == null || name.isBlank()) {
            String email = identity.email();
            name = email.contains("@") ? email.substring(0, email.indexOf('@')) : email;
        }
        name = name.trim();
        return name.length() > 100 ? name.substring(0, 100) : name;
    }

    private String roleLabel(Role role) {
        return switch (role) {
            case SHOPKEEPER -> "Shopkeeper";
            case INFLUENCER -> "Influencer";
            case ADMIN -> "Admin";
        };
    }
}
