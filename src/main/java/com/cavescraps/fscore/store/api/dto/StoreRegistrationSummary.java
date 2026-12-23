package com.cavescraps.fscore.store.api.dto;

import com.cavescraps.fscore.store.entity.RegisteredStore.ApprovalStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record StoreRegistrationSummary(
        UUID storeId,
        String storeName,
        String address,
        BigDecimal latitude,
        BigDecimal longitude,
        String managerName,
        String managerPhone,
        ApprovalStatus approvalStatus,
        Instant submittedAt
) {
}
