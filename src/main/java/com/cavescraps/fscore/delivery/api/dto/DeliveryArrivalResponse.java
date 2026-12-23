package com.cavescraps.fscore.delivery.api.dto;

import java.util.UUID;

public record DeliveryArrivalResponse(UUID luggageId, UUID assignmentId, long quoteVersion, long amountMinor,
                                      String currency) {
}
