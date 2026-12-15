package com.setabite.backend.security.ratelimit;

public record RateLimitResult(boolean allowed, long retryAfterSeconds) {
}