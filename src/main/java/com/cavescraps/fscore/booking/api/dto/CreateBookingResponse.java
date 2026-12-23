package com.cavescraps.fscore.booking.api.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record CreateBookingResponse(
        UUID luggageId,
        String referenceCode,
        Instant scheduledPickupTime,
        Instant estimatedPickupTime,
        Instant scheduledDeliveryTime,
        int pieceCount,
        BigDecimal estimatedTotalKg,
        Instant createdAt
) {
}
