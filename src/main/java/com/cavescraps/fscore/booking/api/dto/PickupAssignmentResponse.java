package com.cavescraps.fscore.booking.api.dto;

import java.time.Instant;
import java.util.UUID;

import com.cavescraps.fscore.luggage.entity.LuggageAssignment.AssignmentStatus;
import com.cavescraps.fscore.luggage.entity.LuggageAssignment.LegType;

public record PickupAssignmentResponse(
        UUID assignmentId,
        UUID luggageId,
        UUID guardianId,
        LegType legType,
        AssignmentStatus status,
        Instant assignedAt,
        Instant acceptedAt
) {
}
