package com.cavescraps.fscore.delivery;

import com.cavescraps.fscore.bff.BastionAuthClient;
import com.cavescraps.fscore.bff.BffSessionStore;
import com.cavescraps.fscore.delivery.api.dto.DeliveryCompletionRequest;
import com.cavescraps.fscore.delivery.api.dto.DeliveryCompletionResponse;
import com.cavescraps.fscore.delivery.api.dto.DeliveryArrivalResponse;
import com.cavescraps.fscore.delivery.api.dto.DeliveryExceptionRequest;
import com.cavescraps.fscore.delivery.api.dto.DeliveryExceptionResponse;
import com.cavescraps.fscore.delivery.application.DeliveryService;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Objects;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
public class GuardianDeliveryController {

    private static final String BFF_COOKIE_NAME = "__Host-Http-FS_SESSION";

    private final DeliveryService deliveryService;
    private final BffSessionStore bffSessionStore;
    private final BastionAuthClient bastionAuthClient;

    public GuardianDeliveryController(
            DeliveryService deliveryService,
            BffSessionStore bffSessionStore,
            BastionAuthClient bastionAuthClient
    ) {
        this.deliveryService = Objects.requireNonNull(deliveryService, "deliveryService must not be null");
        this.bffSessionStore = Objects.requireNonNull(bffSessionStore, "bffSessionStore must not be null");
        this.bastionAuthClient = Objects.requireNonNull(bastionAuthClient, "bastionAuthClient must not be null");
    }

    @PostMapping("/api/v1/guardian/bookings/{luggageId}/delivery-arrival")
    public ResponseEntity<DeliveryArrivalResponse> arriveAtDrop(
            @PathVariable UUID luggageId,
            HttpServletRequest request
    ) {
        UUID guardianId = parseSubject(authenticatedUser(request).subjectId());
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(deliveryService.arriveAtDrop(luggageId, guardianId));
    }

    @PostMapping("/api/v1/guardian/bookings/{luggageId}/delivery-otp")
    public ResponseEntity<Void> requestDeliveryOtp(
            @PathVariable UUID luggageId,
            HttpServletRequest request
    ) {
        UUID guardianId = parseSubject(authenticatedUser(request).subjectId());
        deliveryService.requestDeliveryOtp(luggageId, guardianId);
        return ResponseEntity.accepted()
                .cacheControl(CacheControl.noStore())
                .build();
    }

    @PostMapping("/api/v1/guardian/bookings/{luggageId}/delivery-completion")
    public ResponseEntity<DeliveryCompletionResponse> completeDelivery(
            @PathVariable UUID luggageId,
            @RequestBody DeliveryCompletionRequest requestBody,
            HttpServletRequest request
    ) {
        if (requestBody == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Delivery completion request is required");
        }
        try {
            requestBody.validate();
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid delivery completion request", ex);
        }
        UUID guardianId = parseSubject(authenticatedUser(request).subjectId());
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(deliveryService.completeDelivery(luggageId, guardianId, requestBody));
    }

    @PostMapping("/api/v1/guardian/bookings/{luggageId}/delivery-exceptions")
    public ResponseEntity<DeliveryExceptionResponse> reportDeliveryException(
            @PathVariable UUID luggageId,
            @RequestBody DeliveryExceptionRequest requestBody,
            HttpServletRequest request
    ) {
        if (requestBody == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Delivery exception request is required");
        }
        try {
            requestBody.validate();
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid delivery exception request", ex);
        }
        UUID guardianId = parseSubject(authenticatedUser(request).subjectId());
        return ResponseEntity.status(HttpStatus.CREATED)
                .cacheControl(CacheControl.noStore())
                .body(deliveryService.reportDeliveryException(luggageId, guardianId, requestBody));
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
