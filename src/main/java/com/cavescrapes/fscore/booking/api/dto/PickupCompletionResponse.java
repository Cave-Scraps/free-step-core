package com.cavescrapes.fscore.booking.api.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.cavescrapes.fscore.luggage.entity.LuggageAssignment.AssignmentStatus;
import com.cavescrapes.fscore.luggage.entity.LuggagePiece.PieceType;
import com.cavescrapes.fscore.luggage.entity.LuggagePiece.ServiceType;

public record PickupCompletionResponse(
        UUID luggageId,
        UUID assignmentId,
        AssignmentStatus assignmentStatus,
        Instant actualPickupTime,
        boolean customerAcknowledged,
        int estimatedPieceCount,
        int actualPieceCount,
        int pieceCountDifference,
        BigDecimal estimatedTotalKg,
        BigDecimal verifiedTotalKg,
        BigDecimal weightDifferenceKg,
        List<PieceComparison> pieces,
        PricingUpdate pricing
) {
    public PickupCompletionResponse {
        pieces = List.copyOf(pieces);
    }

    public enum InventoryStatus {
        COLLECTED,
        NOT_COLLECTED,
        ADDITIONAL
    }

    public record PieceComparison(
            UUID bookedPieceId,
            Integer bookedPieceNumber,
            PieceType estimatedPieceType,
            ServiceType estimatedServiceType,
            String estimatedDescription,
            BigDecimal estimatedWeightKg,
            Integer actualPieceNumber,
            PieceType verifiedPieceType,
            ServiceType verifiedServiceType,
            String verifiedDescription,
            BigDecimal verifiedWeightKg,
            BigDecimal weightDifferenceKg,
            String sealTagCode,
            List<String> pickupPhotoRefs,
            InventoryStatus status
    ) {
        public PieceComparison {
            pickupPhotoRefs = List.copyOf(pickupPhotoRefs);
        }
    }

    public record PricingUpdate(long amountMinor) {
    }
}
