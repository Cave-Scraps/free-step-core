package com.cavescraps.fscore.luggage.entity;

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
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "luggage_assignments")
public class LuggageAssignment {

    public enum LegType {
        PICKUP,
        LAUNDRY_DROPOFF,
        LAUNDRY_PICKUP,
        DELIVERY
    }

    public enum AssignmentStatus {
        ASSIGNED,
        ACCEPTED,
        IN_PROGRESS,
        AWAITING_CUSTOMER_ACKNOWLEDGMENT,
        CUSTOMER_ACKNOWLEDGED,
        CUSTOMER_ACKNOWLEDGMENT_REJECTED,
        COMPLETED,
        FAILED,
        REASSIGNED,
        CANCELLED
    }

    public enum DeliveryFailureReasonCode {
        CUSTOMER_UNAVAILABLE,
        CUSTOMER_REFUSED_HANDOFF,
        DROP_LOCATION_INACCESSIBLE,
        CUSTOMER_CHANGED_LOCATION,
        SAFETY_CONCERN,
        OTHER
    }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "luggage_id", nullable = false)
    private Luggage luggage;

    @Column(name = "guardian_id", nullable = false)
    private UUID guardianId;

    @Enumerated(EnumType.STRING)
    @Column(name = "leg_type", nullable = false, length = 32)
    private LegType legType;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    private AssignmentStatus status;

    @Column(name = "assigned_at", nullable = false)
    private Instant assignedAt;

    @Column(name = "accepted_at")
    private Instant acceptedAt;

    @Column(name = "actual_pickup_time")
    private Instant actualPickupTime;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @Column(name = "delivery_dropoff_location_ref", length = 255)
    private String deliveryDropoffLocationRef;

    @Enumerated(EnumType.STRING)
    @Column(name = "delivery_failure_reason_code", length = 40)
    private DeliveryFailureReasonCode deliveryFailureReasonCode;

    @Column(name = "delivery_failure_reason", length = 1000)
    private String deliveryFailureReason;

    @Column(name = "delivery_failed_at")
    private Instant deliveryFailedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "replacement_delivery_assignment_id")
    private LuggageAssignment replacementDeliveryAssignment;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "current_location_ref", columnDefinition = "jsonb")
    private Map<String, Object> currentLocationRef;

    @Column(name = "last_updated_at", nullable = false)
    private Instant lastUpdatedAt;

    protected LuggageAssignment() {
    }

    public LuggageAssignment(
            Luggage luggage,
            UUID guardianId,
            LegType legType,
            AssignmentStatus status,
            Instant assignedAt,
            Instant acceptedAt,
            Instant completedAt,
            Map<String, Object> currentLocationRef
    ) {
        this.luggage = Objects.requireNonNull(luggage, "luggage must not be null");
        this.guardianId = Objects.requireNonNull(guardianId, "guardianId must not be null");
        this.legType = Objects.requireNonNull(legType, "legType must not be null");
        this.status = Objects.requireNonNull(status, "status must not be null");
        this.assignedAt = assignedAt;
        this.acceptedAt = acceptedAt;
        this.completedAt = completedAt;
        setCurrentLocationRef(currentLocationRef);
    }

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now();
        if (assignedAt == null) {
            assignedAt = now;
        }
        lastUpdatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        lastUpdatedAt = Instant.now();
    }

    public void setCurrentLocationRef(Map<String, Object> currentLocationRef) {
        this.currentLocationRef = currentLocationRef == null
                ? null
                : new LinkedHashMap<>(currentLocationRef);
    }

    private static String requireNonBlank(String value, String name) {
        Objects.requireNonNull(value, name + " must not be null");
        String normalized = value.trim();
        if (normalized.isEmpty()) {
            throw new IllegalArgumentException(name + " must not be blank");
        }
        return normalized;
    }

    public UUID getId() {
        return id;
    }

    public long getVersion() {
        return version;
    }

    public Luggage getLuggage() {
        return luggage;
    }

    public UUID getGuardianId() {
        return guardianId;
    }

    public LegType getLegType() {
        return legType;
    }

    public AssignmentStatus getStatus() {
        return status;
    }

    public void accept(Instant acceptedAt) {
        if (status != AssignmentStatus.ASSIGNED) {
            throw new IllegalStateException("Only an assigned leg can be accepted");
        }
        this.status = AssignmentStatus.ACCEPTED;
        this.acceptedAt = Objects.requireNonNull(acceptedAt, "acceptedAt must not be null");
    }

    public void startPickup() {
        if (legType != LegType.PICKUP || status != AssignmentStatus.ACCEPTED) {
            throw new IllegalStateException("Only an accepted pickup can be started");
        }
        status = AssignmentStatus.IN_PROGRESS;
    }

    public void awaitCustomerAcknowledgment() {
        if ((legType != LegType.PICKUP && legType != LegType.DELIVERY)
                || (status != AssignmentStatus.IN_PROGRESS
                && status != AssignmentStatus.CUSTOMER_ACKNOWLEDGMENT_REJECTED)) {
            throw new IllegalStateException("Only an in-progress leg can request customer acknowledgment");
        }
        status = AssignmentStatus.AWAITING_CUSTOMER_ACKNOWLEDGMENT;
    }

    public void rejectCustomerAcknowledgment() {
        if (status != AssignmentStatus.AWAITING_CUSTOMER_ACKNOWLEDGMENT) {
            throw new IllegalStateException("Customer acknowledgment is not pending");
        }
        status = AssignmentStatus.CUSTOMER_ACKNOWLEDGMENT_REJECTED;
    }

    public void recordCustomerAcknowledgment() {
        if (status != AssignmentStatus.AWAITING_CUSTOMER_ACKNOWLEDGMENT) {
            throw new IllegalStateException("Customer acknowledgment is not pending");
        }
        status = AssignmentStatus.CUSTOMER_ACKNOWLEDGED;
    }

    public Instant getAssignedAt() {
        return assignedAt;
    }

    public Instant getAcceptedAt() {
        return acceptedAt;
    }

    public Instant getActualPickupTime() {
        return actualPickupTime;
    }

    public void recordActualPickupTime(Instant actualPickupTime) {
        this.actualPickupTime = Objects.requireNonNull(
                actualPickupTime, "actualPickupTime must not be null");
    }

    public void completePickup(Instant completedAt) {
        if (legType != LegType.PICKUP || status != AssignmentStatus.CUSTOMER_ACKNOWLEDGED) {
            throw new IllegalStateException("Pickup can only complete after customer acknowledgment");
        }
        Instant completionTime = Objects.requireNonNull(completedAt, "completedAt must not be null");
        status = AssignmentStatus.COMPLETED;
        actualPickupTime = completionTime;
        this.completedAt = completionTime;
    }

    public void setDeliveryDropoffLocationRef(String dropoffLocationRef) {
        if (legType != LegType.DELIVERY) {
            throw new IllegalStateException("Only delivery assignments can store a dropoff location");
        }
        this.deliveryDropoffLocationRef = requireNonBlank(
                dropoffLocationRef, "dropoffLocationRef");
        if (this.deliveryDropoffLocationRef.length() > 255) {
            throw new IllegalArgumentException("dropoffLocationRef must not exceed 255 characters");
        }
    }

    public void failDelivery(
            DeliveryFailureReasonCode reasonCode,
            String reason,
            Instant failedAt
    ) {
        if (legType != LegType.DELIVERY
                || (status != AssignmentStatus.ASSIGNED
                && status != AssignmentStatus.ACCEPTED
                && status != AssignmentStatus.IN_PROGRESS
                && status != AssignmentStatus.AWAITING_CUSTOMER_ACKNOWLEDGMENT
                && status != AssignmentStatus.CUSTOMER_ACKNOWLEDGED
                && status != AssignmentStatus.CUSTOMER_ACKNOWLEDGMENT_REJECTED)) {
            throw new IllegalStateException("Only an active delivery leg can be marked failed");
        }
        this.deliveryFailureReasonCode = Objects.requireNonNull(reasonCode, "reasonCode must not be null");
        this.deliveryFailureReason = requireNonBlank(reason, "reason");
        if (this.deliveryFailureReason.length() > 1000) {
            throw new IllegalArgumentException("reason must not exceed 1000 characters");
        }
        this.deliveryFailedAt = Objects.requireNonNull(failedAt, "failedAt must not be null");
        status = AssignmentStatus.FAILED;
    }

    public void linkReplacementDelivery(LuggageAssignment replacementDeliveryAssignment) {
        Objects.requireNonNull(replacementDeliveryAssignment, "replacementDeliveryAssignment must not be null");
        if (legType != LegType.DELIVERY || status != AssignmentStatus.FAILED) {
            throw new IllegalStateException("A replacement can only be linked from a failed delivery");
        }
        if (replacementDeliveryAssignment == this
                || replacementDeliveryAssignment.getLegType() != LegType.DELIVERY
                || !Objects.equals(luggage.getId(), replacementDeliveryAssignment.getLuggage().getId())) {
            throw new IllegalArgumentException("Replacement must be another delivery for the same luggage");
        }
        if (this.replacementDeliveryAssignment != null) {
            throw new IllegalStateException("A replacement delivery is already linked");
        }
        this.replacementDeliveryAssignment = replacementDeliveryAssignment;
    }

    public void completeDelivery(Instant completedAt) {
        if (legType != LegType.DELIVERY || status != AssignmentStatus.CUSTOMER_ACKNOWLEDGED) {
            throw new IllegalStateException("Delivery can only complete after customer acknowledgment");
        }
        this.status = AssignmentStatus.COMPLETED;
        this.completedAt = Objects.requireNonNull(completedAt, "completedAt must not be null");
    }

    public void cancelPickup(Instant cancelledAt) {
        if (legType != LegType.PICKUP
                || (status != AssignmentStatus.ACCEPTED
                && status != AssignmentStatus.IN_PROGRESS
                && status != AssignmentStatus.AWAITING_CUSTOMER_ACKNOWLEDGMENT
                && status != AssignmentStatus.CUSTOMER_ACKNOWLEDGED
                && status != AssignmentStatus.CUSTOMER_ACKNOWLEDGMENT_REJECTED)) {
            throw new IllegalStateException("Only an accepted pickup leg can be cancelled");
        }
        this.status = AssignmentStatus.CANCELLED;
        this.cancelledAt = Objects.requireNonNull(cancelledAt, "cancelledAt must not be null");
    }

    public Instant getCancelledAt() {
        return cancelledAt;
    }

    public String getDeliveryDropoffLocationRef() {
        return deliveryDropoffLocationRef;
    }

    public DeliveryFailureReasonCode getDeliveryFailureReasonCode() {
        return deliveryFailureReasonCode;
    }

    public String getDeliveryFailureReason() {
        return deliveryFailureReason;
    }

    public Instant getDeliveryFailedAt() {
        return deliveryFailedAt;
    }

    public LuggageAssignment getReplacementDeliveryAssignment() {
        return replacementDeliveryAssignment;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }

    public Map<String, Object> getCurrentLocationRef() {
        return currentLocationRef == null ? null : Map.copyOf(currentLocationRef);
    }

    public Instant getLastUpdatedAt() {
        return lastUpdatedAt;
    }
}
