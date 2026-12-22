package com.cavescrapes.fscore.store.api.dto;

import java.math.BigDecimal;

public record GuardianLocationUpdateRequest(
        BigDecimal latitude,
        BigDecimal longitude,
        String address,
        BigDecimal accuracyMeters
) {
    public void validate() {
        StoreRegistrationRequest.validateCoordinates(latitude, longitude);
        StoreRegistrationRequest.requireOptionalLength(address, "address", 1000);
        if (accuracyMeters != null
                && (accuracyMeters.signum() < 0
                || accuracyMeters.compareTo(BigDecimal.valueOf(10000)) > 0
                || accuracyMeters.scale() > 2)) {
            throw new IllegalArgumentException("accuracyMeters must be between 0 and 10000");
        }
    }
}
