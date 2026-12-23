package com.cavescraps.fscore.booking.api.dto;

import com.cavescraps.fscore.luggage.entity.CustomerAcknowledgment.PaymentTiming;
import com.cavescraps.fscore.luggage.entity.CustomerAcknowledgment.Stage;
import com.cavescraps.fscore.luggage.entity.CustomerAcknowledgment.Status;
import java.time.Instant;

public record CustomerAcknowledgmentResponse(
        Stage stage,
        Status status,
        long quoteVersion,
        long amountMinor,
        String currency,
        PaymentTiming paymentTiming,
        String provider,
        String providerOrderId,
        String paymentStatus,
        Instant respondedAt
) {
}
