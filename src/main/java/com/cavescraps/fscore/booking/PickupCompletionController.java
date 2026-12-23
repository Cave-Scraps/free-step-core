package com.cavescraps.fscore.booking;

import com.cavescraps.fscore.bff.BastionAuthClient;
import com.cavescraps.fscore.bff.BffSessionStore;
import com.cavescraps.fscore.booking.api.dto.PickupCompletionRequest;
import com.cavescraps.fscore.booking.api.dto.PickupCompletionResponse;
import com.cavescraps.fscore.booking.api.dto.PickupHandoffRequest;
import com.cavescraps.fscore.pickup.application.PickupService;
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
public class PickupCompletionController {

    private static final String BFF_COOKIE_NAME = "__Host-Http-FS_SESSION";

    private final PickupService pickupService;
    private final BffSessionStore bffSessionStore;
    private final BastionAuthClient bastionAuthClient;

    public PickupCompletionController(
            PickupService pickupService,
            BffSessionStore bffSessionStore,
            BastionAuthClient bastionAuthClient
    ) {
        this.pickupService = Objects.requireNonNull(pickupService, "pickupService must not be null");
        this.bffSessionStore = Objects.requireNonNull(bffSessionStore, "bffSessionStore must not be null");
        this.bastionAuthClient = Objects.requireNonNull(bastionAuthClient, "bastionAuthClient must not be null");
    }

    @PostMapping("/api/v1/guardian/bookings/{luggageId}/pickup-details/final")
    public ResponseEntity<PickupCompletionResponse> submitFinalPickupDetails(
            @PathVariable UUID luggageId,
            @RequestBody PickupCompletionRequest requestBody,
            HttpServletRequest request
    ) {
        if (requestBody == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Final pickup details are required");
        }
        PickupCompletionRequest body = requestBody;
        try {
            body.validate();
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid final pickup details", ex);
        }
        UUID guardianId = parseSubject(authenticatedUser(request).subjectId());
        PickupCompletionResponse response = pickupService.submitFinalPickupDetails(luggageId, guardianId, body);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(response);
    }

    @PostMapping("/api/v1/guardian/bookings/{luggageId}/pickup-completion")
    public ResponseEntity<PickupCompletionResponse> completePickup(
            @PathVariable UUID luggageId,
            @RequestBody PickupHandoffRequest requestBody,
            HttpServletRequest request
    ) {
        if (requestBody == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Pickup handoff request is required");
        }
        try {
            requestBody.validate();
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid pickup handoff request", ex);
        }
        UUID guardianId = parseSubject(authenticatedUser(request).subjectId());
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(pickupService.completePickup(luggageId, guardianId, requestBody));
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
