package com.setabite.backend.auth.google;

import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken;
import com.google.api.client.googleapis.auth.oauth2.GoogleIdTokenVerifier;
import com.google.api.client.http.javanet.NetHttpTransport;
import com.google.api.client.json.JsonFactory;
import com.google.api.client.json.gson.GsonFactory;
import com.setabite.backend.common.exception.ApiException;
import com.setabite.backend.config.AppProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.security.GeneralSecurityException;
import java.util.Collections;
import java.util.Locale;

@Service
@Slf4j
public class GoogleIdTokenService {

    private static final JsonFactory JSON_FACTORY = GsonFactory.getDefaultInstance();

    private final GoogleIdTokenVerifier verifier;

    public GoogleIdTokenService(AppProperties props) {
        String clientId = props.getGoogle().getClientId();
        if (clientId == null || clientId.isBlank()) {
            log.warn("app.google.client-id set nahi hai: Google login/signup band rahega");
            this.verifier = null;
        } else {
            // signature, expiry, issuer aur audience (= hamara client id) yahi library check karti hai
            this.verifier = new GoogleIdTokenVerifier.Builder(new NetHttpTransport(), JSON_FACTORY)
                    .setAudience(Collections.singletonList(clientId))
                    .build();
        }
    }

    public GoogleIdentity verify(String idToken) {
        if (verifier == null) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "GOOGLE_NOT_CONFIGURED",
                    "Google login abhi available nahi hai");
        }

        GoogleIdToken token;
        try {
            token = GoogleIdToken.parse(JSON_FACTORY, idToken);
        } catch (IOException | IllegalArgumentException e) {
            throw invalid();
        }

        try {
            if (!verifier.verify(token)) {
                throw invalid();
            }
        } catch (GeneralSecurityException e) {
            throw invalid();
        } catch (IOException e) {
            log.error("Google ki public keys fetch nahi ho payi", e);
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "GOOGLE_UNAVAILABLE",
                    "Google se verify nahi ho paya, thodi der baad try karo");
        }

        GoogleIdToken.Payload payload = token.getPayload();
        if (!Boolean.TRUE.equals(payload.getEmailVerified()) || payload.getEmail() == null) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "GOOGLE_EMAIL_NOT_VERIFIED",
                    "Google account ki email verified nahi hai");
        }

        String name = payload.get("name") instanceof String s ? s : null;
        return new GoogleIdentity(
                payload.getSubject(),
                payload.getEmail().trim().toLowerCase(Locale.ROOT),
                name);
    }

    private ApiException invalid() {
        return new ApiException(HttpStatus.UNAUTHORIZED, "GOOGLE_TOKEN_INVALID",
                "Google token galat ya expire ho gaya");
    }
}
