package com.cavescrapes.fscore.delivery.api.dto;

import com.cavescrapes.fscore.luggage.entity.LuggageAssignment.DeliveryFailureReasonCode;

public record DeliveryExceptionRequest(
        DeliveryFailureReasonCode reasonCode,
        String reason,
        String newDropoffLocationRef
) {
    public void validate() {
        if (reasonCode == null) {
            throw new IllegalArgumentException("A delivery exception reason code is required");
        }
        if (reason == null || reason.isBlank() || reason.trim().length() > 1000) {
            throw new IllegalArgumentException("A reason of at most 1000 characters is required");
        }
        if (newDropoffLocationRef == null || newDropoffLocationRef.isBlank()
                || newDropoffLocationRef.trim().length() > 255) {
            throw new IllegalArgumentException(
                    "A new dropoff location of at most 255 characters is required");
        }
    }
}
