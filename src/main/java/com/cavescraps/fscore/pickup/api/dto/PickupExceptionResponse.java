package com.cavescraps.fscore.pickup.api.dto;

import com.cavescraps.fscore.luggage.entity.Luggage.CancellationReasonCode;
import com.cavescraps.fscore.luggage.entity.LuggageAssignment.AssignmentStatus;
import java.time.Instant;
import java.util.UUID;

public record PickupExceptionResponse(
        UUID luggageId,
        UUID assignmentId,
        boolean bookingCancelled,
        AssignmentStatus assignmentStatus,
        CancellationReasonCode reasonCode,
        String reason,
        Instant cancelledAt
) {
}
