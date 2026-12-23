package com.cavescraps.fscore.booking.api.dto;

public record DeliveryAcknowledgmentRequest(long quoteVersion, Boolean delivered) {

    public void validate() {
        if (quoteVersion < 1 || delivered == null) {
            throw new IllegalArgumentException("A quote version and delivery acknowledgment are required");
        }
    }
}
