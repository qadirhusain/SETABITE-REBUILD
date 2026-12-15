package com.setabite.backend.common.exception;

import java.time.Instant;
import java.util.Map;

public record ErrorResponse(
        Instant timestamp, int status, String error, String code,
        String message, Map<String, String> fieldErrors) {}
