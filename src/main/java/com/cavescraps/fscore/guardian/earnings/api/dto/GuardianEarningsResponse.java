package com.cavescraps.fscore.guardian.earnings.api.dto;

import java.math.BigDecimal;
import java.util.List;

public record GuardianEarningsResponse(
        BigDecimal sharePercent,
        List<CurrencyBalance> accruedBalances,
        long pendingPricingCount,
        long pendingPaymentCount
) {
    public GuardianEarningsResponse {
        accruedBalances = List.copyOf(accruedBalances);
    }

    public record CurrencyBalance(String currency, long amountMinor) {
    }
}
