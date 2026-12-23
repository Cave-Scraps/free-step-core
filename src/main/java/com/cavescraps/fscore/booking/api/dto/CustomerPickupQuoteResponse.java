package com.cavescraps.fscore.booking.api.dto;

import com.cavescraps.fscore.luggage.entity.CustomerAcknowledgment.Status;
import java.util.Map;

public record CustomerPickupQuoteResponse(
        long quoteVersion,
        long amountMinor,
        String currency,
        Map<String, Long> paymentBreakdown,
        Status acknowledgmentStatus,
        PickupCompletionResponse finalDetails
) {
    public CustomerPickupQuoteResponse {
        paymentBreakdown = Map.copyOf(paymentBreakdown);
    }
}
