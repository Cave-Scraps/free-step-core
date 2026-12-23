package com.cavescraps.fscore.guardian.earnings.api.dto;

import com.cavescraps.fscore.guardian.earnings.entity.GuardianEarning.Status;
import java.time.Instant;
import java.util.UUID;

public record GuardianEarningTransactionResponse(
        UUID earningId,
        UUID luggageId,
        UUID deliveryAssignmentId,
        int shareBasisPoints,
        Long serviceAmountMinor,
        String currency,
        Long earningAmountMinor,
        Status status,
        Instant recordedAt
) {
}
