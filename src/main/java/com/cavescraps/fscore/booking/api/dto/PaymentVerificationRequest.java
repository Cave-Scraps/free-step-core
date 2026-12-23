package com.cavescraps.fscore.booking.api.dto;

import com.cavescraps.fscore.luggage.entity.CustomerAcknowledgment.Stage;

public record PaymentVerificationRequest(Stage stage, String orderId, String paymentId, String signature) {

    public void validate() {
        if (stage == null || blank(orderId) || blank(paymentId) || blank(signature)) {
            throw new IllegalArgumentException("A payment stage, order, payment, and signature are required");
        }
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank() || value.length() > 512;
    }
}
