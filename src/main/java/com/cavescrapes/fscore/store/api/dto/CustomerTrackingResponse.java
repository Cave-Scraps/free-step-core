package com.cavescrapes.fscore.store.api.dto;

import com.cavescrapes.fscore.store.api.dto.CurrentLuggageLocationResponse.GuardianPosition;
import com.cavescrapes.fscore.store.api.dto.CurrentLuggageLocationResponse.StoredPlace;
import com.cavescrapes.fscore.store.entity.LuggageStorageLocation.LocationType;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record CustomerTrackingResponse(
        UUID luggageId,
        String dropoffLocationRef,
        LocationType currentLocationType,
        StoredPlace storedPlace,
        GuardianPosition guardianPosition,
        Instant actualDeliveryTime,
        List<LocationEvent> locationHistory
) {
    public CustomerTrackingResponse {
        locationHistory = List.copyOf(locationHistory);
    }

    public record LocationEvent(
            UUID eventId,
            LocationType locationType,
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
}
