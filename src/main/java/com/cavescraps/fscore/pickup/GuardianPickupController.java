package com.cavescraps.fscore.pickup;

import com.cavescraps.fscore.bff.BastionAuthClient;
import com.cavescraps.fscore.bff.BffSessionStore;
import com.cavescraps.fscore.common.api.dto.PageResponse;
import com.cavescraps.fscore.common.application.HistoryQuerySupport;
import com.cavescraps.fscore.luggage.entity.LuggageAssignment.AssignmentStatus;
import com.cavescraps.fscore.pickup.api.dto.GuardianPickupDetails;
import com.cavescraps.fscore.pickup.api.dto.GuardianPickupHistoryItem;
import com.cavescraps.fscore.pickup.api.dto.GuardianPickupSummary;
import com.cavescraps.fscore.pickup.api.dto.PickupExceptionRequest;
import com.cavescraps.fscore.pickup.api.dto.PickupExceptionResponse;
import com.cavescraps.fscore.pickup.application.PickupService;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.bind.annotation.RequestParam;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@Tag(name = "pickup")
public class GuardianPickupController {

    private static final String BFF_COOKIE_NAME = "__Host-Http-FS_SESSION";

    private final PickupService pickupService;
    private final BffSessionStore bffSessionStore;
    private final BastionAuthClient bastionAuthClient;

    public GuardianPickupController(
            PickupService pickupService,
            BffSessionStore bffSessionStore,
            BastionAuthClient bastionAuthClient
    ) {
        this.pickupService = Objects.requireNonNull(pickupService, "pickupService must not be null");
        this.bffSessionStore = Objects.requireNonNull(bffSessionStore, "bffSessionStore must not be null");
        this.bastionAuthClient = Objects.requireNonNull(bastionAuthClient, "bastionAuthClient must not be null");
    }

    @GetMapping("/api/v1/guardian/bookings/pickups")
    public ResponseEntity<List<GuardianPickupSummary>> assignedPickups(HttpServletRequest request) {
        UUID guardianId = parseSubject(authenticatedUser(request).subjectId());
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(pickupService.assignedPickups(guardianId));
    }

    @GetMapping("/api/v1/guardian/bookings/pickups/history")
    public ResponseEntity<PageResponse<GuardianPickupHistoryItem>> pickupHistory(
            @RequestParam(required = false) AssignmentStatus status,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "" + HistoryQuerySupport.DEFAULT_PAGE_SIZE) int size,
            HttpServletRequest request
    ) {
        UUID guardianId = parseSubject(authenticatedUser(request).subjectId());
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(pickupService.pickupHistory(guardianId, status, from, to, search, page, size));
    }

    @PostMapping("/api/v1/guardian/bookings/{luggageId}/pickup-otp")
    public ResponseEntity<Void> requestPickupOtp(
            @PathVariable UUID luggageId,
            HttpServletRequest request
    ) {
        UUID guardianId = parseSubject(authenticatedUser(request).subjectId());
        pickupService.requestPickupOtp(luggageId, guardianId);
        return ResponseEntity.accepted()
                .cacheControl(CacheControl.noStore())
                .build();
    }

    @PostMapping("/api/v1/guardian/bookings/{luggageId}/pickup-arrival")
    public ResponseEntity<Void> arriveAtPickup(
            @PathVariable UUID luggageId,
            HttpServletRequest request
    ) {
        UUID guardianId = parseSubject(authenticatedUser(request).subjectId());
        pickupService.arriveAtPickup(luggageId, guardianId);
        return ResponseEntity.noContent()
                .cacheControl(CacheControl.noStore())
                .build();
    }

    @GetMapping("/api/v1/guardian/bookings/{luggageId}/pickup-details")
    public ResponseEntity<GuardianPickupDetails> pickupDetails(
            @PathVariable UUID luggageId,
            HttpServletRequest request
    ) {
        UUID guardianId = parseSubject(authenticatedUser(request).subjectId());
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(pickupService.pickupDetails(luggageId, guardianId));
    }

    @PostMapping("/api/v1/guardian/bookings/{luggageId}/pickup-exceptions")
    public ResponseEntity<PickupExceptionResponse> reportPickupException(
            @PathVariable UUID luggageId,
            @RequestBody PickupExceptionRequest requestBody,
            HttpServletRequest request
    ) {
        if (requestBody == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Pickup exception request is required");
        }
        try {
            requestBody.validate();
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid pickup exception request", ex);
        }
        UUID guardianId = parseSubject(authenticatedUser(request).subjectId());
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(pickupService.cancelPickup(luggageId, guardianId, requestBody));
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
