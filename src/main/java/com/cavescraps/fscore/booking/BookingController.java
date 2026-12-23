package com.cavescraps.fscore.booking;

import java.util.Objects;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.cavescraps.fscore.bff.BffSessionStore;
import com.cavescraps.fscore.booking.api.dto.CreateBookingRequest;
import com.cavescraps.fscore.booking.api.dto.CreateBookingResponse;
import com.cavescraps.fscore.booking.application.BookingService;
import com.cavescraps.fscore.customer.CustomerService;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;

@RestController
@RequestMapping("/api/v1/customer/bookings")
public class BookingController {

    private static final String BFF_COOKIE_NAME = "__Host-Http-FS_SESSION";

    private final BookingService bookingService;
    private final BffSessionStore bffSessionStore;
    private final CustomerService customerService;

    public BookingController(
            BookingService bookingService,
            BffSessionStore bffSessionStore,
            CustomerService customerService
    ) {
        this.bookingService = Objects.requireNonNull(bookingService, "bookingService must not be null");
        this.bffSessionStore = Objects.requireNonNull(bffSessionStore, "bffSessionStore must not be null");
        this.customerService = Objects.requireNonNull(customerService, "customerService must not be null");
    }

    @PostMapping
    public ResponseEntity<CreateBookingResponse> createBooking(
            @RequestBody CreateBookingRequest request,
            HttpServletRequest httpRequest
    ) {
        UUID customerId = resolveCustomerId(httpRequest);
        CreateBookingResponse response;
        try {
            response = bookingService.createBooking(customerId, request);
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid booking request", ex);
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    private UUID resolveCustomerId(HttpServletRequest request) {
        String sessionId = findSessionId(request);
        if (sessionId == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Customer session is required");
        }
        BffSessionStore.BffSession session = bffSessionStore.find(sessionId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED, "Customer session is invalid or expired"));

        return customerService.customerId(session.accessToken());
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
