package com.setabite.backend.security.ratelimit;

public enum RateLimitGroup {
    LOGIN, REGISTER, OTP, REFRESH, CONTACT, GENERAL;

    public static RateLimitGroup classify(String path) {
        return switch (path) {
            case "/api/auth/login", "/api/auth/google/login" -> LOGIN;
            case "/api/auth/register", "/api/auth/google/signup" -> REGISTER;
            case "/api/auth/verify-otp", "/api/auth/resend-otp",
                 "/api/auth/forgot-password", "/api/auth/reset-password" -> OTP;
            case "/api/auth/refresh", "/api/auth/logout" -> REFRESH;
            case "/api/public/contact" -> CONTACT;
            default -> GENERAL;
        };
    }
}
