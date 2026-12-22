package com.cavescrapes.fscore.delivery.entity;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import com.cavescrapes.fscore.luggage.entity.Luggage;
import com.cavescrapes.fscore.luggage.entity.LuggageAssignment;
import com.cavescrapes.fscore.luggage.entity.LuggageAssignment.DeliveryFailureReasonCode;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "delivery_exceptions")
public class DeliveryException {

    public enum EscalationStatus {
        PENDING_DISPATCH_REVIEW
    }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "luggage_id", nullable = false)
    private Luggage luggage;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "failed_delivery_assignment_id", nullable = false)
    private LuggageAssignment failedDeliveryAssignment;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "replacement_delivery_assignment_id", nullable = false)
    private LuggageAssignment replacementDeliveryAssignment;

    @Column(name = "guardian_id", nullable = false)
    private UUID guardianId;

    @Enumerated(EnumType.STRING)
    @Column(name = "reason_code", nullable = false, length = 40)
    private DeliveryFailureReasonCode reasonCode;

    @Column(name = "reason", nullable = false, length = 1000)
    private String reason;

    @Column(name = "previous_dropoff_location_ref", nullable = false, length = 255)
    private String previousDropoffLocationRef;

    @Column(name = "new_dropoff_location_ref", nullable = false, length = 255)
    private String newDropoffLocationRef;

    @Enumerated(EnumType.STRING)
    @Column(name = "escalation_status", nullable = false, length = 32)
    private EscalationStatus escalationStatus;

    @Column(name = "reported_at", nullable = false, updatable = false)
    private Instant reportedAt;

    protected DeliveryException() {
    }

    public DeliveryException(
            Luggage luggage,
            LuggageAssignment failedDeliveryAssignment,
            LuggageAssignment replacementDeliveryAssignment,
            UUID guardianId,
            DeliveryFailureReasonCode reasonCode,
            String reason,
            String previousDropoffLocationRef,
            String newDropoffLocationRef,
            Instant reportedAt
    ) {
        this.luggage = Objects.requireNonNull(luggage, "luggage must not be null");
        this.failedDeliveryAssignment = Objects.requireNonNull(
                failedDeliveryAssignment, "failedDeliveryAssignment must not be null");
        this.replacementDeliveryAssignment = Objects.requireNonNull(
                replacementDeliveryAssignment, "replacementDeliveryAssignment must not be null");
        this.guardianId = Objects.requireNonNull(guardianId, "guardianId must not be null");
        this.reasonCode = Objects.requireNonNull(reasonCode, "reasonCode must not be null");
        this.reason = requireNonBlank(reason, "reason", 1000);
        this.previousDropoffLocationRef = requireNonBlank(
                previousDropoffLocationRef, "previousDropoffLocationRef", 255);
        this.newDropoffLocationRef = requireNonBlank(
                newDropoffLocationRef, "newDropoffLocationRef", 255);
        this.escalationStatus = EscalationStatus.PENDING_DISPATCH_REVIEW;
        this.reportedAt = Objects.requireNonNull(reportedAt, "reportedAt must not be null");
    }

    private static String requireNonBlank(String value, String name, int maxLength) {
        Objects.requireNonNull(value, name + " must not be null");
        String normalized = value.trim();
        if (normalized.isEmpty() || normalized.length() > maxLength) {
            throw new IllegalArgumentException(name + " must be non-blank and at most "
                    + maxLength + " characters");
        }
        return normalized;
    }

    public UUID getId() {
        return id;
    }

    public Luggage getLuggage() {
        return luggage;
    }

    public LuggageAssignment getReplacementDeliveryAssignment() {
        return replacementDeliveryAssignment;
    }

    public LuggageAssignment getFailedDeliveryAssignment() {
        return failedDeliveryAssignment;
    }

    public UUID getGuardianId() {
        return guardianId;
    }

    public DeliveryFailureReasonCode getReasonCode() {
        return reasonCode;
    }

    public String getReason() {
        return reason;
    }

    public String getPreviousDropoffLocationRef() {
        return previousDropoffLocationRef;
    }

    public String getNewDropoffLocationRef() {
        return newDropoffLocationRef;
    }

    public EscalationStatus getEscalationStatus() {
        return escalationStatus;
    }

    public Instant getReportedAt() {
        return reportedAt;
    }
}
