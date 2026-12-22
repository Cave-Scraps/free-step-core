package com.cavescrapes.fscore.pickup.api.dto;

import com.cavescrapes.fscore.luggage.entity.Luggage.CancellationReasonCode;

public record PickupExceptionRequest(
        CancellationReasonCode reasonCode,
        String reason
) {
    public void validate() {
        if (reasonCode == null) {
            throw new IllegalArgumentException("A pickup exception reason code is required");
        }
        if (reason == null || reason.isBlank() || reason.trim().length() > 1000) {
            throw new IllegalArgumentException("A reason of at most 1000 characters is required");
        }
    }
}
