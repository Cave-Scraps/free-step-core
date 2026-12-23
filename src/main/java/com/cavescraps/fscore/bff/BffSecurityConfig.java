package com.cavescraps.fscore.bff;

import java.time.Clock;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

@Configuration
@EnableWebSecurity
public class BffSecurityConfig {

    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    public CorsConfigurationSource bffCorsConfigurationSource(
            @Value("${bff.allowed-origins:http://localhost:3000,http://localhost:5173}")
            List<String> allowedOrigins
    ) {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(allowedOrigins);
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("Content-Type", "X-BFF-Request"));
        configuration.setAllowCredentials(true);
        configuration.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", configuration);
        return source;
    }

    @Bean
    public SecurityFilterChain bffSecurityFilterChain(HttpSecurity http) throws Exception {
        http
                .cors(Customizer.withDefaults())
                .csrf(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .sessionManagement(session ->
                        session.sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED))
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers(HttpMethod.GET,
                                "/api/v1/customer/login", "/api/v1/customer/callback", "/api/v1/customer/me",
                                "/api/v1/customer/profile",
                                "/api/v1/customer/bookings",
                                "/api/v1/guardian/login", "/api/v1/guardian/me", "/api/v1/guardian/profile",
                                "/api/v1/guardian/bookings/pickups",
                                "/api/v1/guardian/bookings/pickups/history",
                                "/api/v1/guardian/bookings/*/pickup-details",
                                "/api/v1/guardian/earnings",
                                "/api/v1/guardian/earnings/transactions",
                                "/api/v1/guardian/earnings/withdrawals",
                                "/api/v1/stores/registrations/me",
                                "/api/v1/guardian/stores",
                                "/api/v1/guardian/bookings/*/location",
                                "/api/v1/customer/bookings/*/tracking",
                                "/api/v1/customer/bookings/*/pickup-acknowledgment",
                                "/api/v1/customer/bookings/*/delivery-acknowledgment")
                        .permitAll()
                        .requestMatchers(HttpMethod.GET,
                                "/api/v1/dispatcher/delivery-exceptions")
                        .permitAll()
                        .requestMatchers(HttpMethod.GET,
                                "/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**")
                        .permitAll()
                        .requestMatchers(HttpMethod.PATCH,
                                "/api/v1/customer/profile", "/api/v1/guardian/profile")
                        .permitAll()
                        .requestMatchers(HttpMethod.POST,
                                "/api/v1/customer/register", "/api/v1/customer/refresh",
                                "/api/v1/customer/logout", "/api/v1/customer/bookings",
                                "/api/v1/customer/bookings/*/pickup-acknowledgment",
                                "/api/v1/customer/bookings/*/delivery-acknowledgment",
                                "/api/v1/customer/bookings/*/payments/verify",
                                "/api/v1/guardian/register",
                                "/api/v1/dispatcher/bookings/*/pickup-assignment",
                                "/api/v1/guardian/bookings/*/accept-pickup",
                                "/api/v1/guardian/bookings/*/pickup-completion",
                                "/api/v1/guardian/bookings/*/pickup-details/final",
                                "/api/v1/guardian/bookings/*/pickup-arrival",
                                "/api/v1/guardian/bookings/*/pickup-otp",
                                "/api/v1/guardian/bookings/*/pickup-exceptions",
                                "/api/v1/guardian/bookings/*/delivery-otp",
                                "/api/v1/guardian/bookings/*/delivery-arrival",
                                "/api/v1/guardian/bookings/*/delivery-completion",
                                "/api/v1/guardian/bookings/*/delivery-exceptions",
                                "/api/v1/guardian/earnings/withdrawals",
                                "/api/v1/stores/registrations",
                                "/api/v1/guardian/bookings/*/store-location",
                                "/api/v1/guardian/bookings/*/store-location/retrieved")
                        .permitAll()
                        .requestMatchers(HttpMethod.PUT,
                                "/api/v1/guardian/bookings/*/location")
                        .permitAll()
                        .requestMatchers("/actuator/health", "/actuator/info")
                        .permitAll()
                        .anyRequest()
                        .denyAll());
        return http.build();
    }
}
