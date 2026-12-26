package com.setabite.backend.security.ratelimit;

import com.setabite.backend.config.AppProperties;
import com.setabite.backend.store.CounterStore;
import org.springframework.stereotype.Service;

import java.time.Duration;

@Service
public class RateLimitService {

    private final AppProperties.RateLimit config;
    private final CounterStore counters;

    public RateLimitService(AppProperties props, CounterStore counters) {
        this.config = props.getRateLimit();
        this.counters = counters;
    }

    /** Fixed window: pehli request se window shuru, limit se zyada hui toh block jab tak window khatam na ho. */
    public RateLimitResult check(RateLimitGroup group, String ipKey) {
        AppProperties.Rule rule = ruleFor(group);
        CounterStore.Counter counter = counters.increment(
                "rl:" + group.name() + ":" + ipKey, Duration.ofSeconds(rule.getWindowSeconds()));
        return new RateLimitResult(counter.count() <= rule.getLimit(), Math.max(1L, counter.ttlSeconds()));
    }

    private AppProperties.Rule ruleFor(RateLimitGroup group) {
        return switch (group) {
            case LOGIN -> config.getLogin();
            case REGISTER -> config.getRegister();
            case OTP -> config.getOtp();
            case REFRESH -> config.getRefresh();
            case GENERAL -> config.getGeneral();
            case CONTACT -> config.getContact();
        };
    }
}