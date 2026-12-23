package com.cavescraps.fscore.booking;

import com.cavescraps.fscore.bff.BastionAuthClient;
import com.cavescraps.fscore.bff.BffSessionStore;
import com.cavescraps.fscore.booking.api.dto.CustomerAcknowledgmentRequest;
import com.cavescraps.fscore.booking.api.dto.CustomerAcknowledgmentResponse;
import com.cavescraps.fscore.booking.api.dto.CustomerPickupQuoteResponse;
import com.cavescraps.fscore.booking.api.dto.DeliveryAcknowledgmentRequest;
import com.cavescraps.fscore.booking.api.dto.PaymentVerificationRequest;
import com.cavescraps.fscore.booking.application.CustomerLifecycleService;
import com.cavescraps.fscore.pickup.application.PickupService;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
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

@RestController
public class CustomerLifecycleController {

    private static final String BFF_COOKIE_NAME = "__Host-Http-FS_SESSION";

    private final CustomerLifecycleService lifecycleService;
    private final PickupService pickupService;
    private final BffSessionStore bffSessionStore;
    private final BastionAuthClient bastionAuthClient;

    public CustomerLifecycleController(
            CustomerLifecycleService lifecycleService,
            PickupService pickupService,
            BffSessionStore bffSessionStore,
            BastionAuthClient bastionAuthClient
    ) {
        this.lifecycleService = Objects.requireNonNull(lifecycleService);
        this.pickupService = Objects.requireNonNull(pickupService);
        this.bffSessionStore = Objects.requireNonNull(bffSessionStore);
        this.bastionAuthClient = Objects.requireNonNull(bastionAuthClient);
    }

    @GetMapping("/api/v1/customer/bookings/{luggageId}/pickup-acknowledgment")
    public ResponseEntity<CustomerPickupQuoteResponse> pickupQuote(
            @PathVariable UUID luggageId,
            HttpServletRequest request
    ) {
        UUID customerId = customerId(request);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(pickupService.customerPickupQuote(luggageId, customerId));
    }

    @PostMapping("/api/v1/customer/bookings/{luggageId}/pickup-acknowledgment")
    public ResponseEntity<CustomerAcknowledgmentResponse> acknowledgePickup(
            @PathVariable UUID luggageId,
            @RequestBody CustomerAcknowledgmentRequest requestBody,
            HttpServletRequest request
    ) {
        if (requestBody == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Pickup acknowledgment is required");
        }
        try {
            requestBody.validate();
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid pickup acknowledgment", ex);
        }
        BastionAuthClient.UserClaims user = authenticatedUser(request);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(lifecycleService.acknowledgePickup(
                        luggageId, parseCustomerId(user), user, requestBody));
    }

    @PostMapping("/api/v1/customer/bookings/{luggageId}/delivery-acknowledgment")
    public ResponseEntity<CustomerAcknowledgmentResponse> acknowledgeDelivery(
            @PathVariable UUID luggageId,
            @RequestBody DeliveryAcknowledgmentRequest requestBody,
            HttpServletRequest request
    ) {
        if (requestBody == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Delivery acknowledgment is required");
        }
        try {
            requestBody.validate();
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid delivery acknowledgment", ex);
        }
        BastionAuthClient.UserClaims user = authenticatedUser(request);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(lifecycleService.acknowledgeDelivery(
                        luggageId, parseCustomerId(user), user, requestBody));
    }

    @GetMapping("/api/v1/customer/bookings/{luggageId}/delivery-acknowledgment")
    public ResponseEntity<CustomerAcknowledgmentResponse> deliveryAcknowledgment(
            @PathVariable UUID luggageId,
            HttpServletRequest request
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(lifecycleService.deliveryAcknowledgment(luggageId, customerId(request)));
    }

    @PostMapping("/api/v1/customer/bookings/{luggageId}/payments/verify")
    public ResponseEntity<CustomerAcknowledgmentResponse> verifyPayment(
            @PathVariable UUID luggageId,
            @RequestBody PaymentVerificationRequest requestBody,
            HttpServletRequest request
    ) {
        if (requestBody == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Payment verification is required");
        }
        try {
            requestBody.validate();
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid payment verification", ex);
        }
        BastionAuthClient.UserClaims user = authenticatedUser(request);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(lifecycleService.verifyPayment(
                        luggageId, parseCustomerId(user), user, requestBody));
    }

    private UUID customerId(HttpServletRequest request) {
        BastionAuthClient.UserClaims user = authenticatedUser(request);
        return parseCustomerId(user);
    }

    private UUID parseCustomerId(BastionAuthClient.UserClaims user) {
        try {
            if (user.subjectId() == null) {
                throw new IllegalArgumentException("subjectId must not be null");
            }
            return UUID.fromString(user.subjectId());
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid Customer subject", ex);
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
