package com.cavescraps.fscore.guardian.earnings.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.cavescraps.fscore.luggage.entity.Luggage;
import com.cavescraps.fscore.luggage.entity.LuggageAssignment;
import com.cavescraps.fscore.luggage.entity.LuggageAssignment.AssignmentStatus;
import com.cavescraps.fscore.luggage.entity.LuggageAssignment.LegType;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class GuardianEarningTest {

    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");

    @Test
    void accruesNinetyPercentRoundedHalfUpAndKeepsItsSnapshotImmutable() {
        UUID guardianId = UUID.randomUUID();
        GuardianEarning earning = earning(guardianId, 105L, "USD", true);

        assertEquals(GuardianEarning.Status.ACCRUED, earning.getStatus());
        assertEquals(95L, earning.getEarningAmountMinor());
        assertEquals(9000, earning.getShareBasisPoints());
        assertThrows(
                IllegalStateException.class,
                () -> earning.reconcile(106L, "USD", true)
        );
    }

    @Test
    void progressesFromPricingToPaymentThenAccrues() {
        UUID guardianId = UUID.randomUUID();
        GuardianEarning earning = earning(guardianId, null, null, false);
        assertEquals(GuardianEarning.Status.PENDING_PRICING, earning.getStatus());

        earning.reconcile(1000L, "USD", false);
        assertEquals(GuardianEarning.Status.PENDING_PAYMENT, earning.getStatus());
        assertNull(earning.getEarningAmountMinor());

        earning.reconcile(1000L, "USD", true);
        assertEquals(GuardianEarning.Status.ACCRUED, earning.getStatus());
        assertEquals(900L, earning.getEarningAmountMinor());
    }

    private GuardianEarning earning(
            UUID guardianId,
            Long serviceFeesAmountMinor,
            String currency,
            boolean paymentCaptured
    ) {
        Luggage luggage = new Luggage(
                "FS-TEST",
                UUID.randomUUID(),
                "pickup",
                "dropoff",
                1,
                BigDecimal.ONE,
                null
        );
        LuggageAssignment delivery = new LuggageAssignment(
                luggage,
                guardianId,
                LegType.DELIVERY,
                AssignmentStatus.COMPLETED,
                NOW,
                NOW,
                NOW,
                null
        );
        return new GuardianEarning(
                luggage,
                delivery,
                guardianId,
                9000,
                serviceFeesAmountMinor,
                currency,
                paymentCaptured,
                NOW
        );
    }
}
