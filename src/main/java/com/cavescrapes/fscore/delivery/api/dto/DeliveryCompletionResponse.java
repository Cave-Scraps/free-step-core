package com.cavescrapes.fscore.delivery.api.dto;

import java.time.Instant;
import java.util.UUID;

public record DeliveryCompletionResponse(
        UUID luggageId,
        UUID guardianId,
        Instant actualDeliveryTime
) {
}
