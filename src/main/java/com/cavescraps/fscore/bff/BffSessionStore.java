package com.cavescraps.fscore.bff;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

@Component
public class BffSessionStore {

    private static final Duration SESSION_TTL = Duration.ofMinutes(30);

    private final Map<String, BffSession> sessions = new ConcurrentHashMap<>();
    private final SecureRandom secureRandom = new SecureRandom();
    private final Clock clock;

    public BffSessionStore(Clock clock) {
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
    }

    public String create(String accessToken, String refreshToken, long accessTokenExpiresInSeconds) {
        if (accessToken == null || accessToken.isBlank()) {
            throw new IllegalArgumentException("accessToken must not be blank");
        }
        if (refreshToken == null || refreshToken.isBlank()) {
            throw new IllegalArgumentException("refreshToken must not be blank");
        }
        if (accessTokenExpiresInSeconds <= 0) {
            throw new IllegalArgumentException("accessTokenExpiresInSeconds must be positive");
        }

        Instant now = Instant.now(clock);
        sessions.entrySet().removeIf(entry -> !now.isBefore(entry.getValue().expiresAt()));

        byte[] randomId = new byte[32];
        secureRandom.nextBytes(randomId);
        String sessionId = Base64.getUrlEncoder().withoutPadding().encodeToString(randomId);
        sessions.put(sessionId, new BffSession(
                accessToken,
                refreshToken,
                now.plus(SESSION_TTL),
                now.plusSeconds(accessTokenExpiresInSeconds)
        ));
        return sessionId;
    }

    public Optional<BffSession> find(String sessionId) {
        if (sessionId == null || sessionId.isBlank()) {
            return Optional.empty();
        }
        Instant now = Instant.now(clock);
        BffSession session = sessions.computeIfPresent(sessionId, (key, current) ->
                now.isBefore(current.expiresAt())
                        ? current.withExpiresAt(now.plus(SESSION_TTL))
                        : null);
        return Optional.ofNullable(session);
    }

    public boolean replaceTokens(
            String sessionId,
            String accessToken,
            String refreshToken,
            long accessTokenExpiresInSeconds
    ) {
        if (sessionId == null || sessionId.isBlank()
                || accessToken == null || accessToken.isBlank()
                || refreshToken == null || refreshToken.isBlank()
                || accessTokenExpiresInSeconds <= 0) {
            throw new IllegalArgumentException("A valid session and token pair are required");
        }

        Instant now = Instant.now(clock);
        BffSession updated = sessions.computeIfPresent(sessionId, (key, current) ->
                now.isBefore(current.expiresAt())
                        ? new BffSession(
                                accessToken,
                                refreshToken,
                                now.plus(SESSION_TTL),
                                now.plusSeconds(accessTokenExpiresInSeconds))
                        : null);
        return updated != null;
    }

    public void invalidate(String sessionId) {
        if (sessionId != null) {
            sessions.remove(sessionId);
        }
    }

    public record BffSession(
            String accessToken,
            String refreshToken,
            Instant expiresAt,
            Instant accessTokenExpiresAt
    ) {
        public BffSession {
            Objects.requireNonNull(accessToken, "accessToken must not be null");
            Objects.requireNonNull(refreshToken, "refreshToken must not be null");
            Objects.requireNonNull(expiresAt, "expiresAt must not be null");
            Objects.requireNonNull(accessTokenExpiresAt, "accessTokenExpiresAt must not be null");
        }

        private BffSession withExpiresAt(Instant nextExpiry) {
            return new BffSession(accessToken, refreshToken, nextExpiry, accessTokenExpiresAt);
        }
    }
}
