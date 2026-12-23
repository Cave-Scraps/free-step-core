package com.cavescraps.fscore.bff;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class BffSessionStoreTest {

    @Test
    void keepsTokensBehindAnOpaqueServerSideSessionId() {
        BffSessionStore store = new BffSessionStore(
                Clock.fixed(Instant.parse("2026-12-13T00:00:00Z"), ZoneOffset.UTC)
        );

        String sessionId = store.create("access-token", "refresh-token", 900);

        assertNotEquals("access-token", sessionId);
        BffSessionStore.BffSession session = store.find(sessionId).orElseThrow();
        assertEquals("access-token", session.accessToken());
        assertEquals("refresh-token", session.refreshToken());
        assertEquals(Instant.parse("2026-12-13T00:15:00Z"), session.accessTokenExpiresAt());
        assertEquals(Instant.parse("2026-12-13T00:30:00Z"), session.expiresAt());
    }
}
