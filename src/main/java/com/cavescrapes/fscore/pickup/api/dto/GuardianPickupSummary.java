package com.cavescrapes.fscore.pickup.api.dto;

import com.cavescrapes.fscore.luggage.entity.LuggageAssignment.AssignmentStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record GuardianPickupSummary(
        UUID luggageId,
        String referenceCode,
        String pickupLocationRef,
        Instant scheduledPickupTime,
        Instant estimatedPickupTime,
        AssignmentStatus assignmentStatus,
        Instant assignedAt,
        Instant acceptedAt,
        int estimatedPieceCount,
        BigDecimal estimatedTotalKg
) {
}
