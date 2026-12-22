package com.cavescrapes.fscore.delivery;

import com.cavescrapes.fscore.bff.BastionAuthClient;
import com.cavescrapes.fscore.bff.BffSessionStore;
import com.cavescrapes.fscore.delivery.api.dto.DeliveryExceptionResponse;
import com.cavescrapes.fscore.delivery.application.DeliveryService;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Objects;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
public class DispatcherDeliveryExceptionController {

    private static final String BFF_COOKIE_NAME = "__Host-Http-FS_SESSION";

    private final DeliveryService deliveryService;
    private final BffSessionStore bffSessionStore;
    private final BastionAuthClient bastionAuthClient;

    public DispatcherDeliveryExceptionController(
            DeliveryService deliveryService,
            BffSessionStore bffSessionStore,
            BastionAuthClient bastionAuthClient
    ) {
        this.deliveryService = Objects.requireNonNull(deliveryService, "deliveryService must not be null");
        this.bffSessionStore = Objects.requireNonNull(bffSessionStore, "bffSessionStore must not be null");
        this.bastionAuthClient = Objects.requireNonNull(bastionAuthClient, "bastionAuthClient must not be null");
    }

    @GetMapping("/api/v1/dispatcher/delivery-exceptions")
    public ResponseEntity<List<DeliveryExceptionResponse>> pendingDeliveryExceptions(
            HttpServletRequest request
    ) {
        BastionAuthClient.UserClaims dispatcher = authenticatedUser(request);
        if (dispatcher.roles().stream().noneMatch(role ->
                "ADMIN".equalsIgnoreCase(role) || "DISPATCHER".equalsIgnoreCase(role))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Dispatcher or Admin role is required");
        }
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(deliveryService.pendingDispatcherReview());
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
