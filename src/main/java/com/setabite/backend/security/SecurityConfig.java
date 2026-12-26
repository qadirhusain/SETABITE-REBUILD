package com.setabite.backend.security;

import com.setabite.backend.config.AppProperties;
import com.setabite.backend.security.jwt.JwtAuthFilter;
import com.setabite.backend.security.jwt.JwtService;
import com.setabite.backend.security.jwt.TokenBlacklistService;
import com.setabite.backend.security.ratelimit.RateLimitFilter;
import com.setabite.backend.security.ratelimit.RateLimitService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http, JwtService jwtService,
                                           TokenBlacklistService blacklist,
                                           UserStatusService userStatusService,
                                           RateLimitService rateLimitService,
                                           AppProperties props) throws Exception {
        JwtAuthFilter jwtFilter = new JwtAuthFilter(jwtService, blacklist, userStatusService);
        RateLimitFilter rateLimitFilter = new RateLimitFilter(rateLimitService, props.getRateLimit().isEnabled());
        RestAuthErrorHandler errorHandler = new RestAuthErrorHandler();

        http
                .cors(Customizer.withDefaults())       // CorsConfig ka bean uthata hai, preflight auth se pehle handle
                .csrf(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(a -> a
                        .requestMatchers(HttpMethod.POST,
                                "/api/auth/register", "/api/auth/verify-otp", "/api/auth/resend-otp",
                                "/api/auth/login", "/api/auth/refresh", "/api/auth/logout",
                                "/api/auth/forgot-password", "/api/auth/reset-password",
                                "/api/auth/google/login", "/api/auth/google/signup").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/webhooks/razorpay").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/public/contact").permitAll()
                        .requestMatchers("/actuator/health", "/error").permitAll()
                        .requestMatchers("/api/admin/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/public/**").permitAll()
                        .requestMatchers("/api/influencer/**").hasRole("INFLUENCER")
                        .requestMatchers("/api/shop/**").hasRole("SHOPKEEPER")
                        .anyRequest().authenticated())
                .exceptionHandling(e -> e
                        .authenticationEntryPoint(errorHandler)
                        .accessDeniedHandler(errorHandler))
                .addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class)
                // rate limit JWT se bhi pehle: bekaar requests par token parse ya DB ka kaam nahi
                .addFilterBefore(rateLimitFilter, JwtAuthFilter.class);

        return http.build();
    }
}