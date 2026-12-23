package com.cavescrapes.fscore.customer;

import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.cavescrapes.fscore.bff.BastionAuthClient;
import com.cavescrapes.fscore.bff.BastionOAuthClient;
import com.cavescrapes.fscore.bff.BffSessionStore;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

@RestController
@RequestMapping("/api/v1/customer")
@Tag(name = "customer")
public class CustomerAuthController {

    private static final String STATE_ATTRIBUTE = "freestep.customer.oauth.state";
    private static final String VERIFIER_ATTRIBUTE = "freestep.customer.oauth.verifier";
    private static final String BFF_COOKIE_NAME = "__Host-Http-FS_SESSION";
    private static final String LOGIN_COOKIE_NAME = "__Host-Http-FS_LOGIN";
    private static final Duration BFF_SESSION_COOKIE_TTL = Duration.ofMinutes(30);

    private final BastionOAuthClient bastionOAuthClient;
    private final BastionAuthClient bastionAuthClient;
    private final CustomerService customerService;
    private final BffSessionStore bffSessionStore;
    private final String successRedirectUri;
    private final String bffCookieSameSite;
    private final SecureRandom secureRandom = new SecureRandom();

    public CustomerAuthController(
            BastionOAuthClient bastionOAuthClient,
            BastionAuthClient bastionAuthClient,
            CustomerService customerService,
            BffSessionStore bffSessionStore,
            @Value("${customer.bff.login-success-redirect-uri}") String successRedirectUri,
            @Value("${customer.bff.cookie.same-site:Strict}") String bffCookieSameSite
    ) {
        this.bastionOAuthClient = Objects.requireNonNull(
                bastionOAuthClient, "bastionOAuthClient must not be null");
        this.bastionAuthClient = Objects.requireNonNull(bastionAuthClient, "bastionAuthClient must not be null");
        this.customerService = Objects.requireNonNull(customerService, "customerService must not be null");
        this.bffSessionStore = Objects.requireNonNull(bffSessionStore, "bffSessionStore must not be null");
        if (successRedirectUri == null || successRedirectUri.isBlank()) {
            throw new IllegalArgumentException("login-success-redirect-uri must not be blank");
        }
        this.successRedirectUri = successRedirectUri.trim();
        String normalizedSameSite = Objects.requireNonNull(
                bffCookieSameSite, "bffCookieSameSite must not be null").trim();
        if (!Set.of("strict", "lax", "none").contains(normalizedSameSite.toLowerCase(Locale.ROOT))) {
            throw new IllegalArgumentException("customer.bff.cookie.same-site must be Strict, Lax, or None");
        }
        this.bffCookieSameSite = normalizedSameSite.substring(0, 1).toUpperCase(Locale.ROOT)
                + normalizedSameSite.substring(1).toLowerCase(Locale.ROOT);
    }

    @GetMapping("/login")
    public ResponseEntity<Void> login(HttpServletRequest request) {
        HttpSession session = request.getSession(true);
        String state = randomUrlSafe(32);
        String verifier = randomUrlSafe(32) + randomUrlSafe(16);
        session.setAttribute(STATE_ATTRIBUTE, state);
        session.setAttribute(VERIFIER_ATTRIBUTE, verifier);
        session.setMaxInactiveInterval(300);

        String challenge = BastionOAuthClient.codeChallenge(verifier);
        return ResponseEntity.status(HttpStatus.FOUND)
                .location(bastionOAuthClient.buildAuthorizationUri(state, challenge))
                .cacheControl(CacheControl.noStore())
                .header("Referrer-Policy", "no-referrer")
                .build();
    }

    @GetMapping("/callback")
    public ResponseEntity<Void> callback(
            @RequestParam(required = false) String code,
            @RequestParam(required = false) String state,
            HttpServletRequest request
    ) {
        HttpSession loginSession = request.getSession(false);
        if (loginSession == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid login response");
        }

        Object expectedState = loginSession.getAttribute(STATE_ATTRIBUTE);
        Object codeVerifier = loginSession.getAttribute(VERIFIER_ATTRIBUTE);
        if (!(expectedState instanceof String expected)
                || !(codeVerifier instanceof String verifier)
                || !constantTimeEquals(expected, state)
                || code == null
                || code.isBlank()) {
            loginSession.invalidate();
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid login response");
        }

        loginSession.removeAttribute(STATE_ATTRIBUTE);
        loginSession.removeAttribute(VERIFIER_ATTRIBUTE);
        BastionOAuthClient.OAuthTokenPair pair;
        try {
            pair = bastionOAuthClient.exchangeCode(code, verifier);
        } catch (RestClientException ex) {
            loginSession.invalidate();
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Bastion token exchange failed", ex);
        }

        String bffSessionId = bffSessionStore.create(
                pair.accessToken(),
                pair.refreshToken(),
                pair.expiresInSeconds()
        );
        loginSession.invalidate();

        ResponseCookie bffCookie = ResponseCookie.from(BFF_COOKIE_NAME, bffSessionId)
                .httpOnly(true)
                .secure(true)
                .sameSite(bffCookieSameSite)
                .path("/")
                .maxAge(BFF_SESSION_COOKIE_TTL)
                .build();
        ResponseCookie clearLoginCookie = ResponseCookie.from(LOGIN_COOKIE_NAME, "")
                .httpOnly(true)
                .secure(true)
                .sameSite("Lax")
                .path("/")
                .maxAge(Duration.ZERO)
                .build();

        return ResponseEntity.status(HttpStatus.FOUND)
                .location(java.net.URI.create(successRedirectUri))
                .header(HttpHeaders.SET_COOKIE, bffCookie.toString())
                .header(HttpHeaders.SET_COOKIE, clearLoginCookie.toString())
                .cacheControl(CacheControl.noStore())
                .header("Referrer-Policy", "no-referrer")
                .build();
    }

    @PostMapping("/register")
    public ResponseEntity<CustomerRegistrationResponse> register(
            @RequestBody CustomerRegistrationRequest registrationRequest
    ) {
        if (registrationRequest.email() == null
                || registrationRequest.email().isBlank()
                || registrationRequest.password() == null
                || registrationRequest.password().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Email and password are required");
        }

        BastionAuthClient.RegistrationResponse registration = customerService.register(
                registrationRequest.email(),
                registrationRequest.password(),
                registrationRequest.displayName());

        String sessionId = bffSessionStore.create(
                registration.accessToken(),
                registration.refreshToken(),
                registration.expiresInSeconds()
        );
        return ResponseEntity.status(HttpStatus.CREATED)
                .header(HttpHeaders.SET_COOKIE, sessionCookie(sessionId).toString())
                .cacheControl(CacheControl.noStore())
                .body(new CustomerRegistrationResponse(registration.userId().toString()));
    }

    @PostMapping("/refresh")
    public synchronized ResponseEntity<Void> refresh(HttpServletRequest request) {
        String sessionId = findSessionId(request);
        if (sessionId == null) {
            return unauthorizedAndClear(null);
        }
        BffSessionStore.BffSession session = bffSessionStore.find(sessionId).orElse(null);
        if (session == null) {
            return unauthorizedAndClear(sessionId);
        }

        BastionAuthClient.TokenPairResponse refreshed;
        try {
            refreshed = bastionAuthClient.refresh(session.refreshToken());
        } catch (ResponseStatusException ex) {
            if (ex.getStatusCode() == HttpStatus.UNAUTHORIZED) {
                return unauthorizedAndClear(sessionId);
            }
            throw ex;
        } catch (RestClientException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Bastion refresh failed", ex);
        }

        if (!bffSessionStore.replaceTokens(
                sessionId,
                refreshed.accessToken(),
                refreshed.refreshToken(),
                refreshed.expiresInSeconds())) {
            return unauthorizedAndClear(sessionId);
        }
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, sessionCookie(sessionId).toString())
                .cacheControl(CacheControl.noStore())
                .build();
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(HttpServletRequest request) {
        String sessionId = findSessionId(request);
        BffSessionStore.BffSession session = sessionId == null
                ? null
                : bffSessionStore.find(sessionId).orElse(null);
        bffSessionStore.invalidate(sessionId);

        if (session != null) {
            try {
                bastionAuthClient.revoke(session.refreshToken());
            } catch (ResponseStatusException ex) {
                if (ex.getStatusCode() != HttpStatus.UNAUTHORIZED) {
                    return gatewayFailureAndClearCookie();
                }
            } catch (RestClientException ex) {
                return gatewayFailureAndClearCookie();
            }
        }
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, clearSessionCookie().toString())
                .cacheControl(CacheControl.noStore())
                .build();
    }

    @GetMapping("/me")
    public ResponseEntity<CustomerMeResponse> me(HttpServletRequest request) {
        String sessionId = findSessionId(request);
        if (sessionId == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .header(HttpHeaders.SET_COOKIE, clearSessionCookie().toString())
                    .cacheControl(CacheControl.noStore())
                    .build();
        }
        BffSessionStore.BffSession session = bffSessionStore.find(sessionId).orElse(null);
        if (session == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .header(HttpHeaders.SET_COOKIE, clearSessionCookie().toString())
                    .cacheControl(CacheControl.noStore())
                    .build();
        }

        BastionAuthClient.UserClaims claims;
        try {
            claims = customerService.currentUser(session.accessToken());
        } catch (ResponseStatusException ex) {
            if (ex.getStatusCode() == HttpStatus.UNAUTHORIZED) {
                bffSessionStore.invalidate(sessionId);
                return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                        .header(HttpHeaders.SET_COOKIE, clearSessionCookie().toString())
                        .cacheControl(CacheControl.noStore())
                        .build();
            }
            if (ex.getStatusCode() == HttpStatus.FORBIDDEN) {
                return ResponseEntity.status(HttpStatus.FORBIDDEN)
                        .header(HttpHeaders.SET_COOKIE, sessionCookie(sessionId).toString())
                        .cacheControl(CacheControl.noStore())
                        .build();
            }
            throw ex;
        } catch (RestClientException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Bastion identity validation failed", ex);
        }

        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, sessionCookie(sessionId).toString())
                .cacheControl(CacheControl.noStore())
                .body(new CustomerMeResponse(
                        claims.subjectId(),
                        claims.tenantId(),
                        claims.appId(),
                        claims.roles()
                ));
    }

    @GetMapping("/profile")
    public ResponseEntity<CustomerProfileResponse> profile(HttpServletRequest request) {
        return customerProfile(request, null);
    }

    @PatchMapping("/profile")
    public ResponseEntity<CustomerProfileResponse> updateProfile(
            @RequestBody CustomerProfileUpdateRequest update,
            HttpServletRequest request
    ) {
        if (update.email() != null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Email is read-only");
        }
        if (update.displayName() == null && update.phoneNumber() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "At least one profile field is required");
        }
        return customerProfile(request, update);
    }

    private ResponseEntity<CustomerProfileResponse> customerProfile(
            HttpServletRequest request,
            CustomerProfileUpdateRequest update
    ) {
        String sessionId = findSessionId(request);
        if (sessionId == null) {
            return unauthorizedProfileAndClear(null);
        }
        BffSessionStore.BffSession session = bffSessionStore.find(sessionId).orElse(null);
        if (session == null) {
            return unauthorizedProfileAndClear(sessionId);
        }

        BastionAuthClient.UserProfile profile;
        try {
            profile = update == null
                    ? customerService.profile(session.accessToken())
                    : customerService.updateProfile(
                            session.accessToken(),
                            update.displayName(),
                            update.phoneNumber());
        } catch (ResponseStatusException ex) {
            if (ex.getStatusCode() == HttpStatus.UNAUTHORIZED) {
                return unauthorizedProfileAndClear(sessionId);
            }
            if (ex.getStatusCode() == HttpStatus.FORBIDDEN) {
                return ResponseEntity.status(HttpStatus.FORBIDDEN)
                        .header(HttpHeaders.SET_COOKIE, sessionCookie(sessionId).toString())
                        .cacheControl(CacheControl.noStore())
                        .build();
            }
            throw ex;
        } catch (RestClientException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Bastion profile request failed", ex);
        }

        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, sessionCookie(sessionId).toString())
                .cacheControl(CacheControl.noStore())
                .body(new CustomerProfileResponse(
                        profile.subjectId(),
                        profile.displayName(),
                        profile.email(),
                        profile.phoneNumber()
                ));
    }

    private ResponseEntity<CustomerProfileResponse> unauthorizedProfileAndClear(String sessionId) {
        bffSessionStore.invalidate(sessionId);
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .header(HttpHeaders.SET_COOKIE, clearSessionCookie().toString())
                .cacheControl(CacheControl.noStore())
                .build();
    }

    private ResponseEntity<Void> unauthorizedAndClear(String sessionId) {
        bffSessionStore.invalidate(sessionId);
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .header(HttpHeaders.SET_COOKIE, clearSessionCookie().toString())
                .cacheControl(CacheControl.noStore())
                .build();
    }

    private ResponseEntity<Void> gatewayFailureAndClearCookie() {
        return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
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
            if (BFF_COOKIE_NAME.equals(cookie.getName()) && !cookie.getValue().isBlank()) {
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

    public record CustomerRegistrationRequest(String email, String password, String displayName) {
    }

    public record CustomerRegistrationResponse(String subjectId) {
    }

    public record CustomerMeResponse(
            String subjectId,
            String tenantId,
            String appId,
            java.util.List<String> roles
    ) {
    }

    public record CustomerProfileUpdateRequest(
            String displayName,
            String phoneNumber,
            String email
    ) {
    }

    public record CustomerProfileResponse(
            String subjectId,
            String displayName,
            String email,
            String phoneNumber
    ) {
    }

    private String randomUrlSafe(int byteCount) {
        byte[] bytes = new byte[byteCount];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static boolean constantTimeEquals(String expected, String supplied) {
        return expected != null && supplied != null && MessageDigest.isEqual(
                expected.getBytes(java.nio.charset.StandardCharsets.UTF_8),
                supplied.getBytes(java.nio.charset.StandardCharsets.UTF_8)
        );
    }
}
