package com.cavescrapes.fscore.booking.api.dto;

import com.cavescrapes.fscore.luggage.entity.LuggagePiece.PieceType;
import com.cavescrapes.fscore.luggage.entity.LuggagePiece.ServiceType;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public record PickupCompletionRequest(
        List<VerifiedPieceRequest> pieces,
        List<UUID> missingBookedPieceIds,
        String customerOtp
) {

    public record VerifiedPieceRequest(
            UUID bookedPieceId,
            PieceType pieceType,
            ServiceType serviceType,
            String description,
            BigDecimal actualWeightKg,
            String sealTagCode,
            List<String> photoRefs
    ) {
    }

    public void validate() {
        if (customerOtp == null || customerOtp.isBlank() || customerOtp.length() > 128) {
            throw new IllegalArgumentException("A customer OTP of at most 128 characters is required");
        }
        if (pieces == null || pieces.isEmpty()) {
            throw new IllegalArgumentException("At least one collected luggage piece is required");
        }

        Set<UUID> bookedPieceIds = new HashSet<>();
        for (VerifiedPieceRequest piece : pieces) {
            if (piece == null) {
                throw new IllegalArgumentException("Verified luggage pieces must not be null");
            }
            if (piece.bookedPieceId() != null && !bookedPieceIds.add(piece.bookedPieceId())) {
                throw new IllegalArgumentException("A booked luggage piece can only be verified once");
            }
            if (piece.pieceType() == null || piece.serviceType() == null) {
                throw new IllegalArgumentException("Each collected piece requires a type and service");
            }
            validateWeight(piece.actualWeightKg());
            if (piece.description() != null && piece.description().length() > 1000) {
                throw new IllegalArgumentException("Piece descriptions must not exceed 1000 characters");
            }
            if (piece.sealTagCode() == null || piece.sealTagCode().isBlank()
                    || piece.sealTagCode().trim().length() > 128) {
                throw new IllegalArgumentException("Each collected piece requires a seal code of at most 128 characters");
            }
            if (piece.photoRefs() == null || piece.photoRefs().isEmpty()
                    || piece.photoRefs().stream()
                            .anyMatch(ref -> ref == null || ref.isBlank() || ref.length() > 2048)) {
                throw new IllegalArgumentException("Each collected piece requires valid pickup photo references");
            }
        }

        Set<UUID> missingIds = new HashSet<>();
        if (missingBookedPieceIds != null) {
            for (UUID missingId : missingBookedPieceIds) {
                if (missingId == null || !missingIds.add(missingId)) {
                    throw new IllegalArgumentException("Missing booked piece IDs must be non-null and unique");
                }
                if (bookedPieceIds.contains(missingId)) {
                    throw new IllegalArgumentException(
                            "A booked piece cannot be both collected and marked missing");
                }
            }
        }
    }

    private static void validateWeight(BigDecimal weight) {
        if (weight == null || weight.signum() <= 0) {
            throw new IllegalArgumentException("Each collected piece requires a positive actual weight");
        }
        BigDecimal scaledWeight;
        try {
            scaledWeight = weight.setScale(3, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException ex) {
            throw new IllegalArgumentException(
                    "Actual weights may have at most three decimal places", ex);
        }
        if (scaledWeight.precision() > 8) {
            throw new IllegalArgumentException("A piece weight exceeds the supported range");
        }
    }
}
