package com.cavescrapes.fscore.store.api.dto;

import java.math.BigDecimal;

public record StoreRegistrationRequest(
        String storeName,
        String address,
        BigDecimal latitude,
        BigDecimal longitude,
        String managerName,
        String managerPhone
) {
    public void validate() {
        requireNonBlank(storeName, "storeName", 255);
        requireOptionalLength(address, "address", 1000);
        requireNonBlank(managerName, "managerName", 255);
        requireNonBlank(managerPhone, "managerPhone", 32);
        validateCoordinates(latitude, longitude);
    }

    static void validateCoordinates(BigDecimal latitude, BigDecimal longitude) {
        if (latitude == null || longitude == null
                || latitude.compareTo(BigDecimal.valueOf(-90)) < 0
                || latitude.compareTo(BigDecimal.valueOf(90)) > 0
                || longitude.compareTo(BigDecimal.valueOf(-180)) < 0
                || longitude.compareTo(BigDecimal.valueOf(180)) > 0) {
            throw new IllegalArgumentException("Valid latitude and longitude are required");
        }
        if (latitude.scale() > 7 || longitude.scale() > 7) {
            throw new IllegalArgumentException("Coordinates may have at most seven decimal places");
        }
    }

    static void requireNonBlank(String value, String name, int maxLength) {
        if (value == null || value.isBlank() || value.trim().length() > maxLength) {
            throw new IllegalArgumentException(name + " must be non-blank and at most " + maxLength + " characters");
        }
    }

    static void requireOptionalLength(String value, String name, int maxLength) {
        if (value != null && value.length() > maxLength) {
            throw new IllegalArgumentException(name + " must not exceed " + maxLength + " characters");
        }
    }
}
