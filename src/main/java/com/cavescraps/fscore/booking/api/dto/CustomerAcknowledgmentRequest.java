package com.cavescraps.fscore.booking.api.dto;

import com.cavescraps.fscore.luggage.entity.CustomerAcknowledgment.PaymentTiming;

public record CustomerAcknowledgmentRequest(
        long quoteVersion,
        Boolean accepted,
        PaymentTiming paymentTiming
) {

    public void validate() {
        if (quoteVersion < 1 || accepted == null) {
            throw new IllegalArgumentException("A quote version and acknowledgment decision are required");
        }
        if (accepted && paymentTiming == null) {
            throw new IllegalArgumentException("Payment timing is required when accepting the quote");
        }
        if (!accepted && paymentTiming != null) {
            throw new IllegalArgumentException("Payment timing must not be sent when rejecting the quote");
        }
    }
}
