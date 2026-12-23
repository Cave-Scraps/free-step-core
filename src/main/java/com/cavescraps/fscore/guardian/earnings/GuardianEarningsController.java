package com.cavescraps.fscore.guardian.earnings;

import com.cavescraps.fscore.bff.BastionAuthClient;
import com.cavescraps.fscore.bff.BffSessionStore;
import com.cavescraps.fscore.guardian.earnings.api.dto.GuardianEarningTransactionResponse;
import com.cavescraps.fscore.guardian.earnings.api.dto.GuardianEarningsResponse;
import com.cavescraps.fscore.guardian.earnings.application.GuardianEarningsService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/guardian/earnings")
@Tag(name = "guardian")
public class GuardianEarningsController {

    private static final String BFF_COOKIE_NAME = "__Host-Http-FS_SESSION";

    private final GuardianEarningsService guardianEarningsService;
    private final BffSessionStore bffSessionStore;
    private final BastionAuthClient bastionAuthClient;

    public GuardianEarningsController(
            GuardianEarningsService guardianEarningsService,
            BffSessionStore bffSessionStore,
            BastionAuthClient bastionAuthClient
    ) {
        this.guardianEarningsService = Objects.requireNonNull(
                guardianEarningsService, "guardianEarningsService must not be null");
        this.bffSessionStore = Objects.requireNonNull(bffSessionStore, "bffSessionStore must not be null");
        this.bastionAuthClient = Objects.requireNonNull(bastionAuthClient, "bastionAuthClient must not be null");
    }

    @GetMapping
    public ResponseEntity<GuardianEarningsResponse> summary(HttpServletRequest request) {
        UUID guardianId = parseSubject(authenticatedUser(request).subjectId());
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(guardianEarningsService.summary(guardianId));
    }

    @GetMapping("/transactions")
    public ResponseEntity<List<GuardianEarningTransactionResponse>> transactions(
            HttpServletRequest request
    ) {
        UUID guardianId = parseSubject(authenticatedUser(request).subjectId());
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(guardianEarningsService.transactions(guardianId));
    }

    private BastionAuthClient.UserClaims authenticatedUser(HttpServletRequest request) {
        String sessionId = findSessionId(request);
        if (sessionId == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "A valid BFF session is required");
        }
        BffSessionStore.BffSession session = bffSessionStore.find(sessionId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED, "BFF session is invalid or expired"));
        return bastionAuthClient.currentUser(session.accessToken());
    }

    private UUID parseSubject(String subjectId) {
        try {
            if (subjectId == null) {
                throw new IllegalArgumentException("subjectId must not be null");
            }
            return UUID.fromString(subjectId);
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid Guardian subject", ex);
        }
    }

    private String findSessionId(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        for (Cookie cookie : cookies) {
            if (BFF_COOKIE_NAME.equals(cookie.getName())
                    && cookie.getValue() != null
                    && !cookie.getValue().isBlank()) {
                return cookie.getValue();
            }
        }
        return null;
    }
}
