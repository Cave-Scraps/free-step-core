package com.cavescraps.fscore.delivery.api.dto;

import com.cavescraps.fscore.delivery.entity.DeliveryException.EscalationStatus;
import com.cavescraps.fscore.luggage.entity.LuggageAssignment.DeliveryFailureReasonCode;
import java.time.Instant;
import java.util.UUID;

public record DeliveryExceptionResponse(
        UUID exceptionId,
        UUID luggageId,
        UUID failedDeliveryAssignmentId,
        UUID replacementDeliveryAssignmentId,
        UUID guardianId,
        DeliveryFailureReasonCode reasonCode,
        String reason,
        String previousDropoffLocationRef,
        String newDropoffLocationRef,
        EscalationStatus escalationStatus,
        Instant reportedAt
) {
}
