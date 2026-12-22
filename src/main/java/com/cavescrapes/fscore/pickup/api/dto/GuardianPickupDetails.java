package com.cavescrapes.fscore.pickup.api.dto;

import com.cavescrapes.fscore.luggage.entity.LuggageAssignment.AssignmentStatus;
import com.cavescrapes.fscore.luggage.entity.LuggagePiece.PieceType;
import com.cavescrapes.fscore.luggage.entity.LuggagePiece.ServiceType;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record GuardianPickupDetails(
        UUID luggageId,
        String referenceCode,
        UUID customerId,
        String customerDisplayName,
        String customerPhoneNumber,
        String pickupLocationRef,
        Instant scheduledPickupTime,
        Instant estimatedPickupTime,
        AssignmentStatus assignmentStatus,
        Instant assignedAt,
        Instant acceptedAt,
        int estimatedPieceCount,
        BigDecimal estimatedTotalKg,
        List<BookedPiece> pieces
) {
    public GuardianPickupDetails {
        pieces = List.copyOf(pieces);
    }

    public record BookedPiece(
            UUID pieceId,
            int pieceNumber,
            PieceType pieceType,
            ServiceType serviceType,
            String description,
            List<String> imageUrls,
            BigDecimal estimatedWeightKg
    ) {
        public BookedPiece {
            imageUrls = List.copyOf(imageUrls);
        }
    }
}
