package com.cavescraps.fscore.guardian.earnings.api.dto;

import com.cavescraps.fscore.guardian.earnings.entity.GuardianWithdrawal.Status;
import java.time.Instant;
import java.util.UUID;

public record GuardianWithdrawalResponse(
        UUID withdrawalRequestId,
        long amountMinor,
        String currency,
        Status status,
        boolean bankAccountProvided,
        boolean upiIdProvided,
        Instant requestedAt
) {
}
