package com.setabite.backend.security.jwt;

import com.setabite.backend.config.AppProperties;
import com.setabite.backend.user.entity.User;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.UUID;

@Service
public class JwtService {

    private final SecretKey key;
    private final long accessExpiryMinutes;

    public JwtService(AppProperties props) {
        byte[] bytes = Decoders.BASE64.decode(props.getJwt().getSecret());
        if (bytes.length < 32) {
            throw new IllegalStateException(
                    "JWT secret base64-decode ke baad kam se kam 32 bytes ka hona chahiye");
        }
        this.key = Keys.hmacShaKeyFor(bytes);
        this.accessExpiryMinutes = props.getJwt().getAccessExpiryMinutes();
    }

    public String generateAccessToken(User user) {
        Instant now = Instant.now();
        return Jwts.builder()
                .id(UUID.randomUUID().toString())          // jti: logout par blacklist hoga
                .subject(user.getId().toString())
                .claim("role", user.getRole().name())
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(accessExpiryMinutes, ChronoUnit.MINUTES)))
                .signWith(key)
                .compact();
    }

    /** Invalid ya expired token par JwtException / IllegalArgumentException throw karta hai. */
    public Claims parse(String token) {
        return Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
    }

    public long getAccessExpirySeconds() {
        return accessExpiryMinutes * 60;
    }
}
