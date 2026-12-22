package com.cavescrapes.fscore.bff;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;

@Component
public class BastionAuthClient {

    private final RestClient restClient = RestClient.create();
    private final String authApiUri;
    private final String clientId;
    private final String clientSecret;
    private final String tenantId;
    private final String appId;

    public BastionAuthClient(
            @Value("${bastion.auth-api-uri}") String authApiUri,
            @Value("${bastion.oauth2.client-id}") String clientId,
            @Value("${bastion.oauth2.client-secret:}") String clientSecret,
            @Value("${bastion.oauth2.tenant-id:default}") String tenantId,
            @Value("${bastion.oauth2.app-id:freestep}") String appId
    ) {
        this.authApiUri = requireNonBlank(authApiUri, "authApiUri").replaceAll("/+$", "");
        this.clientId = requireNonBlank(clientId, "clientId");
        this.clientSecret = clientSecret == null ? "" : clientSecret;
        this.tenantId = requireNonBlank(tenantId, "tenantId");
        this.appId = requireNonBlank(appId, "appId");
    }

    public RegistrationResponse registerUser(String email, String password, String displayName) {
        if (clientSecret.isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE, "Bastion OAuth client secret is not configured");
        }
        UserRegistrationRequest request = new UserRegistrationRequest(email, password, displayName);
        return execute(() -> required(restClient.post()
                .uri(authApiUri + "/register")
                .headers(headers -> headers.setBasicAuth(clientId, clientSecret, StandardCharsets.UTF_8))
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .retrieve()
                .body(RegistrationResponse.class)));
    }

    public TokenPairResponse refresh(String refreshToken) {
        RefreshRequest request = new RefreshRequest(tenantId, appId, refreshToken);
        return execute(() -> required(restClient.post()
                .uri(authApiUri + "/refresh")
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .retrieve()
                .body(TokenPairResponse.class)));
    }

    public boolean revoke(String refreshToken) {
        RevokeRequest request = new RevokeRequest(tenantId, appId, refreshToken);
        RevokeResponse response = execute(() -> required(restClient.post()
                .uri(authApiUri + "/revoke")
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .retrieve()
                .body(RevokeResponse.class)));
        return response.revoked();
    }

    public UserClaims currentUser(String accessToken) {
        return execute(() -> required(restClient.get()
                .uri(authApiUri + "/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                .retrieve()
                .body(UserClaims.class)));
    }

    public UserProfile profile(String accessToken) {
        return execute(() -> required(restClient.get()
                .uri(authApiUri + "/profile")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                .retrieve()
                .body(UserProfile.class)));
    }

    public UserContact customerContact(UUID customerId) {
        Objects.requireNonNull(customerId, "customerId must not be null");
        if (clientSecret.isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE, "Bastion OAuth client secret is not configured");
        }
        return execute(() -> required(restClient.get()
                .uri(authApiUri + "/service/users/{userId}/contact", customerId)
                .headers(headers -> headers.setBasicAuth(clientId, clientSecret, StandardCharsets.UTF_8))
                .retrieve()
                .body(UserContact.class)));
    }

    public UserProfile updateProfile(String accessToken, String displayName, String phoneNumber) {
        ProfileUpdateRequest request = new ProfileUpdateRequest(displayName, phoneNumber);
        return execute(() -> required(restClient.method(HttpMethod.PATCH)
                .uri(authApiUri + "/profile")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .retrieve()
                .body(UserProfile.class)));
    }

    private <T> T execute(Supplier<T> request) {
        try {
            return request.get();
        } catch (RestClientResponseException ex) {
            int status = ex.getStatusCode().value();
            if (status == HttpStatus.BAD_REQUEST.value()
                    || status == HttpStatus.CONFLICT.value()
                    || status == HttpStatus.NOT_FOUND.value()
                    || status == HttpStatus.UNAUTHORIZED.value()
                    || status == HttpStatus.FORBIDDEN.value()) {
                throw new ResponseStatusException(ex.getStatusCode(), "Bastion rejected the request", ex);
            }
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Bastion request failed", ex);
        }
    }

    private static <T> T required(T value) {
        if (value == null) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Bastion returned an empty response");
        }
        return value;
    }

    private static String requireNonBlank(String value, String name) {
        Objects.requireNonNull(value, name + " must not be null");
        String normalized = value.trim();
        if (normalized.isEmpty()) {
            throw new IllegalArgumentException(name + " must not be blank");
        }
        return normalized;
    }

    public record UserRegistrationRequest(String email, String password, String displayName) {
    }

    public record RegistrationResponse(
            String accessToken,
            String tokenType,
            long expiresInSeconds,
            String refreshToken,
            UUID userId,
            String tenantId
    ) {
    }

    private record RefreshRequest(String tenantId, String appId, String refreshToken) {
    }

    public record TokenPairResponse(
            String tokenType,
            String accessToken,
            String refreshToken,
            Instant issuedAt,
            long expiresInSeconds
    ) {
    }

    private record RevokeRequest(String tenantId, String appId, String token) {
    }

    private record RevokeResponse(boolean revoked, Instant revokedAt) {
    }

    public record UserClaims(String subjectId, String tenantId, String appId, List<String> roles) {
        public UserClaims {
            roles = roles == null ? List.of() : List.copyOf(roles);
        }
    }

    private record ProfileUpdateRequest(String displayName, String phoneNumber) {
    }

    public record UserProfile(
            String subjectId,
            String tenantId,
            String appId,
            List<String> roles,
            String displayName,
            String email,
            String phoneNumber
    ) {
        public UserProfile {
            roles = roles == null ? List.of() : List.copyOf(roles);
        }
    }

    public record UserContact(String displayName, String phoneNumber) {
    }
}
