package com.cavescrapes.fscore.guardian;

import java.net.URI;
import java.time.Duration;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.cavescrapes.fscore.bff.BffSessionStore;
import com.cavescrapes.fscore.guardian.application.GuardianService;

@RestController
@RequestMapping("/api/v1/guardian")
@Tag(name = "guardian")
public class GuardianController {

    private static final String BFF_COOKIE_NAME = "__Host-Http-FS_SESSION";
    private static final Duration BFF_SESSION_COOKIE_TTL = Duration.ofMinutes(30);

    private final GuardianService guardianService;
    private final BffSessionStore bffSessionStore;
    private final String bffCookieSameSite;

    public GuardianController(
            GuardianService guardianService,
            BffSessionStore bffSessionStore,
            @Value("${customer.bff.cookie.same-site:Strict}") String bffCookieSameSite
    ) {
        this.guardianService = Objects.requireNonNull(guardianService, "guardianService must not be null");
        this.bffSessionStore = Objects.requireNonNull(bffSessionStore, "bffSessionStore must not be null");
        String normalizedSameSite = Objects.requireNonNull(
                bffCookieSameSite, "bffCookieSameSite must not be null").trim();
        if (!Set.of("strict", "lax", "none").contains(normalizedSameSite.toLowerCase(Locale.ROOT))) {
            throw new IllegalArgumentException("BFF cookie same-site must be Strict, Lax, or None");
        }
        this.bffCookieSameSite = normalizedSameSite.substring(0, 1).toUpperCase(Locale.ROOT)
                + normalizedSameSite.substring(1).toLowerCase(Locale.ROOT);
    }

    @GetMapping("/login")
    public ResponseEntity<Void> login() {
        return ResponseEntity.status(HttpStatus.FOUND)
                .location(URI.create("/api/v1/customer/login"))
                .cacheControl(CacheControl.noStore())
                .build();
    }

    @PostMapping("/register")
    public ResponseEntity<GuardianRegistrationResponse> register(
            @RequestBody GuardianRegistrationRequest registrationRequest
    ) {
        if (registrationRequest == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Registration details are required");
        }
        GuardianService.GuardianRegistration registration = guardianService.register(
                registrationRequest.email(),
                registrationRequest.password(),
                registrationRequest.displayName());
        String sessionId = bffSessionStore.create(
                registration.accessToken(),
                registration.refreshToken(),
                registration.expiresInSeconds());
        return ResponseEntity.status(HttpStatus.CREATED)
                .header(HttpHeaders.SET_COOKIE, sessionCookie(sessionId).toString())
                .cacheControl(CacheControl.noStore())
                .body(new GuardianRegistrationResponse(
                        registration.subjectId().toString(),
                        registration.approvalStatus()));
    }

    @GetMapping("/me")
    public ResponseEntity<GuardianService.GuardianMe> me(HttpServletRequest request) {
        return withSession(request, guardianService::me);
    }

    @GetMapping("/profile")
    public ResponseEntity<GuardianService.GuardianDetails> profile(HttpServletRequest request) {
        return withSession(request, guardianService::profile);
    }

    @PatchMapping("/profile")
    public ResponseEntity<GuardianService.GuardianDetails> updateProfile(
            @RequestBody GuardianProfileUpdateRequest update,
            HttpServletRequest request
    ) {
        if (update == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Profile update is required");
        }
        if (update.email() != null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Email is read-only");
        }
        if (update.displayName() == null && update.phoneNumber() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "At least one profile field is required");
        }
        return withSession(
                request,
                accessToken -> guardianService.updateProfile(
                        accessToken, update.displayName(), update.phoneNumber()));
    }

    private <T> ResponseEntity<T> withSession(
            HttpServletRequest request,
            Function<String, T> operation
    ) {
        String sessionId = findSessionId(request);
        if (sessionId == null) {
            return unauthorizedAndClear(null);
        }
        BffSessionStore.BffSession session = bffSessionStore.find(sessionId).orElse(null);
        if (session == null) {
            return unauthorizedAndClear(sessionId);
        }
        try {
            return ResponseEntity.ok()
                    .header(HttpHeaders.SET_COOKIE, sessionCookie(sessionId).toString())
                    .cacheControl(CacheControl.noStore())
                    .body(operation.apply(session.accessToken()));
        } catch (ResponseStatusException ex) {
            if (ex.getStatusCode() == HttpStatus.UNAUTHORIZED) {
                return unauthorizedAndClear(sessionId);
            }
            if (ex.getStatusCode() == HttpStatus.FORBIDDEN) {
                return ResponseEntity.status(HttpStatus.FORBIDDEN)
                        .header(HttpHeaders.SET_COOKIE, sessionCookie(sessionId).toString())
                        .cacheControl(CacheControl.noStore())
                        .build();
            }
            throw ex;
        }
    }

    private <T> ResponseEntity<T> unauthorizedAndClear(String sessionId) {
        bffSessionStore.invalidate(sessionId);
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .header(HttpHeaders.SET_COOKIE, clearSessionCookie().toString())
                .cacheControl(CacheControl.noStore())
                .build();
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

    private ResponseCookie sessionCookie(String sessionId) {
        return ResponseCookie.from(BFF_COOKIE_NAME, sessionId)
                .httpOnly(true)
                .secure(true)
                .sameSite(bffCookieSameSite)
                .path("/")
                .maxAge(BFF_SESSION_COOKIE_TTL)
                .build();
    }

    private ResponseCookie clearSessionCookie() {
        return ResponseCookie.from(BFF_COOKIE_NAME, "")
                .httpOnly(true)
                .secure(true)
                .sameSite(bffCookieSameSite)
                .path("/")
                .maxAge(Duration.ZERO)
                .build();
    }

    public record GuardianRegistrationRequest(String email, String password, String displayName) {
    }

    public record GuardianRegistrationResponse(
            String subjectId,
            com.cavescrapes.fscore.guardian.entity.GuardianProfile.ApprovalStatus approvalStatus
    ) {
    }

    public record GuardianProfileUpdateRequest(String displayName, String phoneNumber, String email) {
    }
}
