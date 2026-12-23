package com.cavescraps.fscore.booking.api.dto;

public record PickupHandoffRequest(String customerOtp) {

    public void validate() {
        if (customerOtp == null || customerOtp.isBlank() || customerOtp.length() > 128) {
            throw new IllegalArgumentException("A customer OTP of at most 128 characters is required");
        }
    }
}
