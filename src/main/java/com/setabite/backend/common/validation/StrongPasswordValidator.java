package com.setabite.backend.common.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

public class StrongPasswordValidator implements ConstraintValidator<StrongPassword, String> {

    private static final int MIN_LENGTH = 8;
    private static final int MAX_LENGTH = 64;
    private static final int BCRYPT_MAX_BYTES = 72;

    /** Jo rules poore nahi hote unki list (khali = password strong hai). */
    public static List<String> missingRules(String value) {
        List<String> missing = new ArrayList<>();

        if (value.length() < MIN_LENGTH
                || value.length() > MAX_LENGTH
                || value.getBytes(StandardCharsets.UTF_8).length > BCRYPT_MAX_BYTES) {
            missing.add("8 se 64 characters");
        }
        if (value.chars().noneMatch(Character::isUpperCase)) {
            missing.add("1 uppercase letter");
        }
        if (value.chars().noneMatch(Character::isLowerCase)) {
            missing.add("1 lowercase letter");
        }
        if (value.chars().noneMatch(c -> !Character.isLetterOrDigit(c) && !Character.isWhitespace(c))) {
            missing.add("1 special character");
        }
        return missing;
    }

    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        if (value == null) {
            return true; // null/blank ko @NotBlank handle karta hai
        }

        List<String> missing = missingRules(value);
        if (missing.isEmpty()) {
            return true;
        }

        context.disableDefaultConstraintViolation();
        context.buildConstraintViolationWithTemplate(
                "Password mein yeh hona chahiye: " + String.join(", ", missing)
        ).addConstraintViolation();
        return false;
    }
}