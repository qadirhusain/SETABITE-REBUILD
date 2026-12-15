package com.setabite.backend.admin;

import com.setabite.backend.common.validation.StrongPasswordValidator;
import com.setabite.backend.config.AppProperties;
import com.setabite.backend.user.entity.User;
import com.setabite.backend.user.enums.Role;
import com.setabite.backend.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

@Slf4j
@Component
@RequiredArgsConstructor
public class AdminSeeder implements ApplicationRunner {

    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    private final AppProperties props;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    // @Transactional jaanbujhkar nahi: duplicate-key par exception pakadni hai, aur outer tx rollback-only ho jaata
    @Override
    public void run(@NonNull ApplicationArguments args) {

        AppProperties.Admin cfg = props.getAdmin();
        boolean noEmail = isBlank(cfg.getEmail());
        boolean noPassword = isBlank(cfg.getPassword());

        if (noEmail && noPassword) {
            log.info("ADMIN_EMAIL / ADMIN_PASSWORD set nahi hain: admin seed skip");
            return;
        }
        if (noEmail || noPassword) {
            throw new IllegalStateException("ADMIN_EMAIL aur ADMIN_PASSWORD dono set karo, ya dono khali chhodo");
        }

        String email = cfg.getEmail().trim().toLowerCase(Locale.ROOT);
        if (!EMAIL.matcher(email).matches() || email.length() > 254) {
            throw new IllegalStateException("ADMIN_EMAIL valid email nahi hai");
        }
        List<String> missing = StrongPasswordValidator.missingRules(cfg.getPassword());
        if (!missing.isEmpty()) {
            throw new IllegalStateException("ADMIN_PASSWORD strong nahi hai, chahiye: " + String.join(", ", missing));
        }

        User existing = userRepository.findByEmail(email).orElse(null);
        if (existing != null) {
            if (existing.getRole() == Role.ADMIN) {
                log.info("Admin {} pehle se maujood hai: seed skip (password env se overwrite nahi hota)", email);
            } else {
                log.error("ADMIN_EMAIL {} par pehle se {} account hai, admin nahi banaya. Alag email use karo.",
                        email, existing.getRole());
            }
            return;
        }

        User admin = new User();
        admin.setFullName(orDefault(cfg.getName(), "Administrator", 100));
        admin.setEmail(email);
        admin.setPhone(orDefault(cfg.getPhone(), "0000000000", 15));
        admin.setCity(orDefault(cfg.getCity(), "HQ", 100));
        admin.setRole(Role.ADMIN);
        admin.setEmailVerified(true);
        admin.setPasswordHash(passwordEncoder.encode(cfg.getPassword()));

        try {
            userRepository.saveAndFlush(admin);
            log.info("Admin seed ho gaya: {}", email);
        } catch (DataIntegrityViolationException e) {
            log.info("Admin {} kisi aur instance ne abhi bana diya: skip", email);
        }
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private String orDefault(String value, String fallback, int maxLength) {
        String v = isBlank(value) ? fallback : value.trim();
        return v.length() > maxLength ? v.substring(0, maxLength) : v;
    }
}
