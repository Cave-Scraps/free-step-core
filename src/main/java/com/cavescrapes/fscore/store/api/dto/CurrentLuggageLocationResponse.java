package com.cavescrapes.fscore.store.api.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import com.cavescrapes.fscore.store.entity.LuggageStorageLocation.LocationType;

public record CurrentLuggageLocationResponse(
        UUID luggageId,
        LocationType currentLocationType,
        StoredPlace storedPlace,
        GuardianPosition guardianPosition,
        Instant actualDeliveryTime
) {
    public record StoredPlace(
            UUID registeredStoreId,
            String placeName,
            String address,
            BigDecimal latitude,
            BigDecimal longitude,
            String managerName,
            String managerPhone,
            UUID managerGuardianId,
            Instant recordedAt
    ) {
    }

    public record GuardianPosition(
            BigDecimal latitude,
            BigDecimal longitude,
            String address,
            BigDecimal accuracyMeters,
            Instant updatedAt
    ) {
    }
}
