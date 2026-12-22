package com.cavescrapes.fscore.store;

import com.cavescrapes.fscore.bff.BastionAuthClient;
import com.cavescrapes.fscore.bff.BffSessionStore;
import com.cavescrapes.fscore.store.api.dto.CurrentLuggageLocationResponse;
import com.cavescrapes.fscore.store.api.dto.CustomerTrackingResponse;
import com.cavescrapes.fscore.store.api.dto.GuardianLocationUpdateRequest;
import com.cavescrapes.fscore.store.api.dto.StorageLocationRequest;
import com.cavescrapes.fscore.store.api.dto.StoreRegistrationRequest;
import com.cavescrapes.fscore.store.api.dto.StoreRegistrationSummary;
import com.cavescrapes.fscore.store.application.StoreService;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
public class StoreController {

    private static final String BFF_COOKIE_NAME = "__Host-Http-FS_SESSION";

    private final StoreService storeService;
    private final BffSessionStore bffSessionStore;
    private final BastionAuthClient bastionAuthClient;

    public StoreController(
            StoreService storeService,
            BffSessionStore bffSessionStore,
            BastionAuthClient bastionAuthClient
    ) {
        this.storeService = Objects.requireNonNull(storeService, "storeService must not be null");
        this.bffSessionStore = Objects.requireNonNull(bffSessionStore, "bffSessionStore must not be null");
        this.bastionAuthClient = Objects.requireNonNull(bastionAuthClient, "bastionAuthClient must not be null");
    }

    @PostMapping("/api/v1/stores/registrations")
    public ResponseEntity<StoreRegistrationSummary> registerStore(
            @RequestBody StoreRegistrationRequest requestBody,
            HttpServletRequest request
    ) {
        validate(requestBody);
        UUID userId = parseSubject(authenticatedUser(request).subjectId());
        return ResponseEntity.status(HttpStatus.CREATED)
                .cacheControl(CacheControl.noStore())
                .body(storeService.registerStore(userId, requestBody));
    }

    @GetMapping("/api/v1/stores/registrations/me")
    public ResponseEntity<List<StoreRegistrationSummary>> myStoreRegistrations(HttpServletRequest request) {
        UUID userId = parseSubject(authenticatedUser(request).subjectId());
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(storeService.myStoreRegistrations(userId));
    }

    @GetMapping("/api/v1/guardian/stores")
    public ResponseEntity<List<StoreRegistrationSummary>> approvedStores(HttpServletRequest request) {
        UUID guardianId = parseSubject(authenticatedUser(request).subjectId());
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(storeService.approvedStores(guardianId));
    }

    @PostMapping("/api/v1/guardian/bookings/{luggageId}/store-location")
    public ResponseEntity<CurrentLuggageLocationResponse> markStoredLocation(
            @PathVariable UUID luggageId,
            @RequestBody StorageLocationRequest requestBody,
            HttpServletRequest request
    ) {
        validate(requestBody);
        UUID guardianId = parseSubject(authenticatedUser(request).subjectId());
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(storeService.markStoredLocation(luggageId, guardianId, requestBody));
    }

    @PostMapping("/api/v1/guardian/bookings/{luggageId}/store-location/retrieved")
    public ResponseEntity<CurrentLuggageLocationResponse> markRetrievedFromStore(
            @PathVariable UUID luggageId,
            HttpServletRequest request
    ) {
        UUID guardianId = parseSubject(authenticatedUser(request).subjectId());
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(storeService.markRetrievedFromStore(luggageId, guardianId));
    }

    @PutMapping("/api/v1/guardian/bookings/{luggageId}/location")
    public ResponseEntity<CurrentLuggageLocationResponse> updateGuardianLocation(
            @PathVariable UUID luggageId,
            @RequestBody GuardianLocationUpdateRequest requestBody,
            HttpServletRequest request
    ) {
        validate(requestBody);
        UUID guardianId = parseSubject(authenticatedUser(request).subjectId());
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(storeService.recordGuardianLocation(luggageId, guardianId, requestBody));
    }

    @GetMapping("/api/v1/guardian/bookings/{luggageId}/location")
    public ResponseEntity<CurrentLuggageLocationResponse> guardianCurrentLocation(
            @PathVariable UUID luggageId,
            HttpServletRequest request
    ) {
        UUID guardianId = parseSubject(authenticatedUser(request).subjectId());
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(storeService.guardianCurrentLocation(luggageId, guardianId));
    }

    @GetMapping("/api/v1/customer/bookings/{luggageId}/tracking")
    public ResponseEntity<CustomerTrackingResponse> customerTracking(
            @PathVariable UUID luggageId,
            HttpServletRequest request
    ) {
        UUID customerId = parseSubject(authenticatedUser(request).subjectId());
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(storeService.customerTracking(luggageId, customerId));
    }

    private void validate(StoreRegistrationRequest body) {
        validateBody(body, "Store registration request is required", "Invalid store registration request");
    }

    private void validate(StorageLocationRequest body) {
        validateBody(body, "Storage location request is required", "Invalid storage location request");
    }

    private void validate(GuardianLocationUpdateRequest body) {
        validateBody(body, "Guardian location request is required", "Invalid Guardian location request");
    }

    private void validateBody(Object body, String missingMessage, String invalidMessage) {
        if (body == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, missingMessage);
        }
        try {
            if (body instanceof StoreRegistrationRequest registration) {
                registration.validate();
            } else if (body instanceof StorageLocationRequest storageLocation) {
                storageLocation.validate();
            } else if (body instanceof GuardianLocationUpdateRequest guardianLocation) {
                guardianLocation.validate();
            }
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, invalidMessage, ex);
        }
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
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid user subject", ex);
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
