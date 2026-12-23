package com.cavescraps.fscore.pickup.api.dto;

import com.cavescraps.fscore.luggage.entity.LuggageAssignment.AssignmentStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record GuardianPickupHistoryItem(
        UUID assignmentId,
        UUID luggageId,
        String referenceCode,
        String pickupLocationRef,
        AssignmentStatus status,
        Instant assignedAt,
        Instant acceptedAt,
        Instant actualPickupTime,
        Instant completedAt,
        Instant cancelledAt,
        Instant scheduledPickupTime,
        Instant estimatedPickupTime,
        int pieceCount,
        BigDecimal estimatedTotalKg
) {
}
