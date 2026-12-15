package com.setabite.backend.auth.service;

import com.setabite.backend.config.AppProperties;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Service;
import org.springframework.web.util.WebUtils;

import java.time.Duration;

@Service
@RequiredArgsConstructor
public class RefreshCookieService {

    private final AppProperties props;

    public ResponseCookie create(String rawToken) {
        return base(rawToken)
                .maxAge(Duration.ofDays(props.getJwt().getRefreshExpiryDays()))
                .build();
    }

    public ResponseCookie clear() {
        return base("").maxAge(Duration.ZERO).build();
    }

    public String read(HttpServletRequest request) {
        jakarta.servlet.http.Cookie cookie = WebUtils.getCookie(request, props.getCookie().getRefreshName());
        return cookie == null ? null : cookie.getValue();
    }

    private ResponseCookie.ResponseCookieBuilder base(String value) {
        return ResponseCookie.from(props.getCookie().getRefreshName(), value)
                .httpOnly(true)
                .secure(props.getCookie().isSecure())
                .sameSite(props.getCookie().getSameSite())
                .path(props.getCookie().getRefreshPath());
    }
}