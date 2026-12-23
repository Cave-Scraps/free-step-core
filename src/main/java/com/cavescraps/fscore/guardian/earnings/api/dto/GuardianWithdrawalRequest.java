package com.cavescraps.fscore.guardian.earnings.api.dto;

import java.util.Locale;

public record GuardianWithdrawalRequest(
        Long amountMinor,
        String currency,
        BankAccountDetails bankAccount,
        String upiId
) {

    public record BankAccountDetails(
            String accountHolderName,
            String accountNumber,
            String ifscCode
    ) {
        public void validate() {
            if (accountHolderName == null || accountHolderName.isBlank()
                    || accountHolderName.trim().length() > 120) {
                throw new IllegalArgumentException(
                        "Bank account holder name must be non-blank and at most 120 characters");
            }
            if (accountNumber == null || !accountNumber.trim().matches("[0-9]{6,18}")) {
                throw new IllegalArgumentException("Bank account number must contain 6 to 18 digits");
            }
            if (ifscCode == null || !ifscCode.trim().matches("(?i)[A-Z]{4}0[A-Z0-9]{6}")) {
                throw new IllegalArgumentException("A valid 11-character IFSC code is required");
            }
        }
    }

    public void validate() {
        if (amountMinor == null || amountMinor <= 0) {
            throw new IllegalArgumentException("A positive withdrawal amount is required");
        }
        if (currency == null || !currency.trim().matches("(?i)[A-Z]{3}")) {
            throw new IllegalArgumentException("A three-letter currency code is required");
        }
        String normalizedUpiId = normalizeUpiId(upiId);
        if (bankAccount == null && normalizedUpiId == null) {
            throw new IllegalArgumentException("Bank account details or a UPI ID is required");
        }
        if (bankAccount != null) {
            bankAccount.validate();
        }
        if (normalizedUpiId != null && !normalizedUpiId.matches("[A-Za-z0-9._-]{2,255}@[A-Za-z0-9.-]{2,64}")) {
            throw new IllegalArgumentException("A valid UPI ID is required");
        }
    }

    public String normalizedCurrency() {
        return currency.trim().toUpperCase(Locale.ROOT);
    }

    public String normalizedUpiId() {
        return normalizeUpiId(upiId);
    }

    private static String normalizeUpiId(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }
}
