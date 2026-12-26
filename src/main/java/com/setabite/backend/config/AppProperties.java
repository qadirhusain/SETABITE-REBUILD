package com.setabite.backend.config;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.List;

@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "app")
public class AppProperties {

    private String refreshPath = "/api/auth/refresh";

    private Jwt jwt = new Jwt();
    private Cookie cookie = new Cookie();
    private Cors cors = new Cors();
    private Mail mail = new Mail();
    private Google google = new Google();
    private Admin admin = new Admin();
    private RateLimit rateLimit = new RateLimit();
    private Redis redis = new Redis();
    private Storage storage = new Storage();
    private Razorpay razorpay = new Razorpay();
    private Invoice invoice = new Invoice();
    private Account account = new Account();

    @Getter
    @Setter
    public static class Mail {
        private boolean enabled = false;
        private String from = "no-reply@setabite.com";
    }

    @Getter
    @Setter
    public static class Jwt {
        private String secret;
        private long accessExpiryMinutes = 15;
        private long refreshExpiryDays = 7;
    }

    @Getter
    @Setter
    public static class Cookie {
        private String refreshName = "refresh_token";
        private String refreshPath = "/api/auth";
        private boolean secure = false;
        private String sameSite = "Lax";
    }

    @Getter
    @Setter
    public static class Cors {
        private List<String> allowedOrigins = List.of("http://localhost:3000",
                "http://localhost:5173");
    }

    @Getter
    @Setter
    public static class Google {
        private String clientId;
    }

    @Getter
    @Setter
    public static class Admin {
        private String email;
        private String password;
        private String name;     // optional, default "Administrator"
        private String phone;    // optional, default "0000000000"
        private String city;     // optional, default "HQ"
    }

    @Getter
    @Setter
    public static class RateLimit {
        private boolean enabled = true;
        private Rule login = new Rule(20, 60);        // 20 requests / 60 second
        private Rule register = new Rule(10, 3600);   // 10 requests / 1 ghanta
        private Rule otp = new Rule(10, 60);
        private Rule refresh = new Rule(120, 60);
        private Rule general = new Rule(300, 60);
        private Rule contact = new Rule(10, 3600);    // contact form: 10 / 1 ghanta per IP
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Rule {
        private int limit;
        private int windowSeconds;
    }

    @Getter
    @Setter
    public static class Redis {
        private boolean enabled = false;
        private String keyPrefix = "setabite:dev:v1:";
    }

    @Getter
    @Setter
    public static class Storage {
        private String localDir = "./private-uploads";
    }

    @Getter
    @Setter
    public static class Razorpay {
        private String keyId = "";
        private String keySecret = "";
        private String webhookSecret = "";
        private String baseUrl = "https://api.razorpay.com/v1";
    }

    @Getter
    @Setter
    public static class Invoice {
        private String sellerName = "SETABITE";
        private String sellerGstin = "";
        private String sellerAddress = "";
        private String sellerState = "Uttar Pradesh";
    }

    @Getter
    @Setter
    public static class Account {
        private int deletionGraceDays = 7;
        private String deletionCron = "0 0 4 * * *";
    }
}
