package com.cavescraps.fscore.bff;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Map;
import java.util.Objects;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.UriComponentsBuilder;
import org.springframework.core.ParameterizedTypeReference;

@Component
public class BastionOAuthClient {

    private final RestClient restClient;
    private final String authorizationUri;
    private final String tokenUri;
    private final String clientId;
    private final String clientSecret;
    private final String redirectUri;

    public BastionOAuthClient(
            @Value("${bastion.oauth2.authorization-uri}") String authorizationUri,
            @Value("${bastion.oauth2.token-uri}") String tokenUri,
            @Value("${bastion.oauth2.client-id}") String clientId,
            @Value("${bastion.oauth2.client-secret:}") String clientSecret,
            @Value("${bastion.oauth2.redirect-uri}") String redirectUri
    ) {
        this.restClient = RestClient.create();
        this.authorizationUri = requireNonBlank(authorizationUri, "authorizationUri");
        this.tokenUri = requireNonBlank(tokenUri, "tokenUri");
        this.clientId = requireNonBlank(clientId, "clientId");
        this.clientSecret = clientSecret == null ? "" : clientSecret;
        this.redirectUri = requireNonBlank(redirectUri, "redirectUri");
    }

    public URI buildAuthorizationUri(String state, String codeChallenge) {
        return UriComponentsBuilder.fromUriString(authorizationUri)
                .queryParam("response_type", "code")
                .queryParam("client_id", clientId)
                .queryParam("redirect_uri", redirectUri)
                .queryParam("state", state)
                .queryParam("code_challenge", codeChallenge)
                .queryParam("code_challenge_method", "S256")
                .build()
                .encode()
                .toUri();
    }

    public OAuthTokenPair exchangeCode(String code, String codeVerifier) {
        if (clientSecret.isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE, "Bastion OAuth client secret is not configured");
        }

        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "authorization_code");
        form.add("code", code);
        form.add("redirect_uri", redirectUri);
        form.add("code_verifier", codeVerifier);

        Map<String, Object> response = restClient.post()
                .uri(tokenUri)
                .headers(headers -> headers.setBasicAuth(clientId, clientSecret, StandardCharsets.UTF_8))
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .retrieve()
                .body(new ParameterizedTypeReference<>() {
                });
        if (response == null) {
            throw new IllegalStateException("Bastion returned an empty token response");
        }
        return new OAuthTokenPair(
                requiredString(response, "access_token"),
                requiredString(response, "refresh_token"),
                requiredNumber(response, "expires_in")
        );
    }

    private static String requiredString(Map<String, Object> response, String name) {
        Object value = response.get(name);
        if (!(value instanceof String text) || text.isBlank()) {
            throw new IllegalStateException("Bastion token response is missing " + name);
        }
        return text;
    }

    private static long requiredNumber(Map<String, Object> response, String name) {
        Object value = response.get(name);
        if (!(value instanceof Number number) || number.longValue() <= 0) {
            throw new IllegalStateException("Bastion token response has invalid " + name);
        }
        return number.longValue();
    }

    private static String requireNonBlank(String value, String fieldName) {
        Objects.requireNonNull(value, fieldName + " must not be null");
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            throw new IllegalArgumentException(fieldName + " must not be blank");
        }
        return trimmed;
    }

    public static String codeChallenge(String verifier) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(verifier.getBytes(StandardCharsets.US_ASCII));
            return java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is unavailable", ex);
        }
    }

    public record OAuthTokenPair(String accessToken, String refreshToken, long expiresInSeconds) {
        public OAuthTokenPair {
            Objects.requireNonNull(accessToken, "accessToken must not be null");
            Objects.requireNonNull(refreshToken, "refreshToken must not be null");
        }
    }
}
