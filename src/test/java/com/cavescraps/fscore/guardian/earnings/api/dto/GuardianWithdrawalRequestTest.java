package com.cavescraps.fscore.guardian.earnings.api.dto;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class GuardianWithdrawalRequestTest {

    @Test
    void acceptsEitherDestinationOrBoth() {
        GuardianWithdrawalRequest.BankAccountDetails bankAccount =
                new GuardianWithdrawalRequest.BankAccountDetails(
                        "Guardian Name", "1234567890", "ABCD0123456");

        assertDoesNotThrow(() ->
                new GuardianWithdrawalRequest(100L, "INR", bankAccount, null).validate());
        assertDoesNotThrow(() ->
                new GuardianWithdrawalRequest(100L, "INR", null, "guardian@okaxis").validate());
        assertDoesNotThrow(() ->
                new GuardianWithdrawalRequest(100L, "INR", bankAccount, "guardian@okaxis").validate());
    }

    @Test
    void rejectsMissingOrIncompletePayoutDestination() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new GuardianWithdrawalRequest(100L, "INR", null, null).validate());
        assertThrows(
                IllegalArgumentException.class,
                () -> new GuardianWithdrawalRequest(
                        100L,
                        "INR",
                        new GuardianWithdrawalRequest.BankAccountDetails("Guardian Name", null, "ABCD0123456"),
                        null
                ).validate());
    }
}
