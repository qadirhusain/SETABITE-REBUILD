package com.setabite.backend.security.ratelimit;

import com.setabite.backend.security.ClientIp;
import com.setabite.backend.security.JsonErrorWriter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.NonNull;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@RequiredArgsConstructor
public class RateLimitFilter extends OncePerRequestFilter {

    private final RateLimitService rateLimitService;
    private final boolean enabled;

    @Override
    protected boolean shouldNotFilter(@NonNull HttpServletRequest request) {
        if (!enabled) {
            return true;
        }
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;                                   // CORS preflight count nahi hota
        }
        String uri = request.getRequestURI();
        return !uri.startsWith("/api/") || uri.startsWith("/api/webhooks/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, @NonNull HttpServletResponse response,
                                    @NonNull FilterChain chain) throws ServletException, IOException {
        RateLimitGroup group = RateLimitGroup.classify(request.getRequestURI());
        RateLimitResult result = rateLimitService.check(group, ClientIp.key(request));

        if (result.allowed()) {
            chain.doFilter(request, response);
            return;
        }

        long retryAfter = result.retryAfterSeconds();
        response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(retryAfter));
        JsonErrorWriter.write(response, HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMITED",
                "Bahut zyada requests. " + retryAfter + " second baad try karo");
    }
}