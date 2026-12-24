package com.setabite.backend.payment.razorpay;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.setabite.backend.common.exception.ApiException;
import com.setabite.backend.config.AppProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/** Razorpay REST calls aur signature check. In methods ko DB transaction ke BAHAR call karo. */
@Slf4j
@Component
public class RazorpayClient {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record RzpOrder(String id, long amount, String currency, String status) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record RzpPayment(String id, long amount, String currency, String status,
                             @JsonProperty("order_id") String orderId,
                             @JsonProperty("error_description") String errorDescription) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record RzpRefund(String id, long amount, String status,
                            @JsonProperty("payment_id") String paymentId) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record RzpPaymentList(List<RzpPayment> items) {
    }

    private final AppProperties.Razorpay props;
    private final RestClient http;

    public RazorpayClient(AppProperties appProperties) {
        this.props = appProperties.getRazorpay();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build());
        factory.setReadTimeout(Duration.ofSeconds(15));
        this.http = RestClient.builder()
                .baseUrl(props.getBaseUrl())
                .requestFactory(factory)
                .build();
    }

    public String keyId() {
        return props.getKeyId();
    }

    public RzpOrder createOrder(long amountPaise, String receipt, Map<String, String> notes) {
        requireEnabled();
        return call("create order", () -> http.post().uri("/orders")
                .headers(this::auth)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("amount", amountPaise, "currency", "INR", "receipt", receipt, "notes", notes))
                .retrieve().body(RzpOrder.class));
    }

    public List<RzpPayment> paymentsOfOrder(String razorpayOrderId) {
        requireEnabled();
        RzpPaymentList list = call("order payments", () -> http.get()
                .uri("/orders/{id}/payments", razorpayOrderId)
                .headers(this::auth)
                .retrieve().body(RzpPaymentList.class));
        return list.items() == null ? List.of() : list.items();
    }

    /** idempotencyKey same rahe toh Razorpay dobara refund nahi banata. */
    public RzpRefund refund(String razorpayPaymentId, long amountPaise, String idempotencyKey) {
        requireEnabled();
        return call("refund", () -> http.post().uri("/payments/{id}/refund", razorpayPaymentId)
                .headers(this::auth)
                .header("X-Refund-Idempotency", idempotencyKey)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("amount", amountPaise))
                .retrieve().body(RzpRefund.class));
    }

    public RzpRefund fetchRefund(String razorpayRefundId) {
        requireEnabled();
        return call("fetch refund", () -> http.get().uri("/refunds/{id}", razorpayRefundId)
                .headers(this::auth)
                .retrieve().body(RzpRefund.class));
    }

    public boolean validCheckoutSignature(String orderId, String paymentId, String signature) {
        requireEnabled();
        byte[] data = (orderId + "|" + paymentId).getBytes(StandardCharsets.UTF_8);
        return matches(data, props.getKeySecret(), signature);
    }

    /** Raw body par hi check: JSON parse karke dobara banaya toh signature fail hoga. */
    public boolean validWebhookSignature(byte[] rawBody, String signature) {
        if (props.getWebhookSecret().isBlank()) {
            return false;
        }
        return matches(rawBody, props.getWebhookSecret(), signature);
    }

    private boolean matches(byte[] data, String secret, String signature) {
        if (signature == null) {
            return false;
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            String expected = HexFormat.of().formatHex(mac.doFinal(data));
            return MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                    signature.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HMAC fail hua", e);
        }
    }

    private void auth(HttpHeaders headers) {
        headers.setBasicAuth(props.getKeyId(), props.getKeySecret());
    }

    private void requireEnabled() {
        if (props.getKeyId().isBlank() || props.getKeySecret().isBlank()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "PAYMENTS_DISABLED",
                    "Online payment abhi chalu nahi hai");
        }
    }

    private <T> T call(String what, Supplier<T> request) {
        try {
            T result = request.get();
            if (result != null) {
                return result;
            }
            log.error("Razorpay {}: khali response", what);
        } catch (RestClientResponseException e) {
            log.error("Razorpay {} fail: {} {}", what, e.getStatusCode(), e.getResponseBodyAsString());
        } catch (RestClientException e) {
            log.error("Razorpay {} fail: {}", what, e.getMessage());
        }
        throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "PAYMENT_GATEWAY_ERROR",
                "Payment service se jawab nahi mila. Thodi der baad dobara try karo");
    }
}