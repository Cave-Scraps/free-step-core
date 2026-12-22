package com.cavescrapes.fscore.store.api.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record StorageLocationRequest(
        UUID registeredStoreId,
        String placeName,
        String address,
        BigDecimal latitude,
        BigDecimal longitude,
        String managerName,
        String managerPhone
) {
    public void validate() {
        if (registeredStoreId != null) {
            if (placeName != null || address != null || latitude != null || longitude != null
                    || managerName != null || managerPhone != null) {
                throw new IllegalArgumentException(
                        "Use either a registered store ID or custom location details, not both");
            }
            return;
        }

        StoreRegistrationRequest.validateCoordinates(latitude, longitude);
        StoreRegistrationRequest.requireOptionalLength(placeName, "placeName", 255);
        StoreRegistrationRequest.requireOptionalLength(address, "address", 1000);
        StoreRegistrationRequest.requireOptionalLength(managerName, "managerName", 255);
        StoreRegistrationRequest.requireOptionalLength(managerPhone, "managerPhone", 32);
        if ((managerName == null) != (managerPhone == null)) {
            throw new IllegalArgumentException("Manager name and phone must be provided together");
        }
    }
}
