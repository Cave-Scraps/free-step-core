package com.cavescraps.fscore.booking.api.dto;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.List;

import com.cavescraps.fscore.luggage.entity.LuggagePiece.PieceType;
import com.cavescraps.fscore.luggage.entity.LuggagePiece.ServiceType;

public record CreateBookingRequest(
        String pickupLocationRef,
        String dropoffLocationRef,
        Instant scheduledPickupTime,
        Instant scheduledDeliveryTime,
        List<PieceRequest> pieces
) {

    public record PieceRequest(
            PieceType pieceType,
            ServiceType serviceType,
            String description,
            List<String> imageUrls,
            BigDecimal estimatedWeightKg
    ) {
    }

    public void validate() {
        requireReference(pickupLocationRef, "pickupLocationRef");
        requireReference(dropoffLocationRef, "dropoffLocationRef");
        if (scheduledDeliveryTime == null) {
            throw new IllegalArgumentException("Scheduled delivery time is required");
        }
        if (scheduledPickupTime != null && !scheduledDeliveryTime.isAfter(scheduledPickupTime)) {
            throw new IllegalArgumentException("Scheduled delivery time must be after scheduled pickup time");
        }
        if (pieces == null || pieces.isEmpty()) {
            throw new IllegalArgumentException("At least one luggage piece is required");
        }
        BigDecimal estimatedTotalKg = BigDecimal.ZERO;
        for (PieceRequest piece : pieces) {
            if (piece == null) {
                throw new IllegalArgumentException("Luggage pieces must not be null");
            }
            if (piece.pieceType() == null || piece.serviceType() == null) {
                throw new IllegalArgumentException("Each piece requires a type and service");
            }
            if (piece.estimatedWeightKg() == null || piece.estimatedWeightKg().signum() <= 0) {
                throw new IllegalArgumentException("Each piece requires a positive estimated weight");
            }
            BigDecimal scaledWeight;
            try {
                scaledWeight = piece.estimatedWeightKg().setScale(3, RoundingMode.UNNECESSARY);
            } catch (ArithmeticException ex) {
                throw new IllegalArgumentException(
                        "Estimated weights may have at most three decimal places", ex);
            }
            if (scaledWeight.precision() > 8) {
                throw new IllegalArgumentException("A piece weight exceeds the supported range");
            }
            estimatedTotalKg = estimatedTotalKg.add(scaledWeight);
            if (piece.description() != null && piece.description().length() > 1000) {
                throw new IllegalArgumentException("Piece descriptions must not exceed 1000 characters");
            }
            if (piece.imageUrls() != null && piece.imageUrls().stream()
                    .anyMatch(url -> url == null || url.isBlank() || url.length() > 2048)) {
                throw new IllegalArgumentException("Image URLs must be non-blank and at most 2048 characters");
            }
        }
        if (estimatedTotalKg.precision() > 10) {
            throw new IllegalArgumentException("The total estimated weight exceeds the supported range");
        }
    }

    private static void requireReference(String value, String name) {
        if (value == null || value.isBlank() || value.trim().length() > 255) {
            throw new IllegalArgumentException(name + " must be non-blank and at most 255 characters");
        }
    }
}
