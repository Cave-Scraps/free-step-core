package com.cavescraps.fscore.booking.api.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record CustomerBookingHistoryItem(
        UUID luggageId,
        String referenceCode,
        Status status,
        String pickupLocationRef,
        String dropoffLocationRef,
        Instant scheduledPickupTime,
        Instant scheduledDeliveryTime,
        Instant actualDeliveryTime,
        Instant createdAt,
        int pieceCount,
        BigDecimal estimatedTotalKg
) {
    public enum Status {
        ACTIVE,
        DELIVERED,
        CANCELLED
    }
}
