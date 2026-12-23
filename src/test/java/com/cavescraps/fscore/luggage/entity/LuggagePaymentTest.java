package com.cavescraps.fscore.luggage.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class LuggagePaymentTest {

    @Test
    void storesDynamicBreakdownAndSumsAllAmountsIncludingServiceFees() {
        LuggagePayment payment = new LuggagePayment(
                new Luggage(
                        "FS-PAYMENT",
                        UUID.randomUUID(),
                        "pickup",
                        "dropoff",
                        1,
                        BigDecimal.ONE,
                        null
                ),
                null,
                "USD",
                Map.of("serviceFees", 1000L, "gst", 180L, "convenience", 20L),
                null,
                LuggagePayment.PaymentStatus.PENDING,
                LuggagePayment.AdjustmentStatus.NONE
        );

        assertEquals(1200L, payment.getQuotedAmountMinor());
        assertEquals(1000L, payment.getServiceFeesMinor());
        assertEquals(3, payment.getPaymentJson().size());
    }

    @Test
    void rejectsNegativeServiceFeesAndNegativeBreakdownTotals() {
        LuggagePayment payment = new LuggagePayment(
                new Luggage(
                        "FS-PAYMENT",
                        UUID.randomUUID(),
                        "pickup",
                        "dropoff",
                        1,
                        BigDecimal.ONE,
                        null
                ),
                null,
                "USD",
                0L,
                null,
                LuggagePayment.PaymentStatus.PENDING,
                LuggagePayment.AdjustmentStatus.NONE
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> payment.recordPaymentJson(Map.of("serviceFees", -1L))
        );
        assertThrows(
                IllegalArgumentException.class,
                () -> payment.recordPaymentJson(Map.of("discount", -1L))
        );
    }
}
