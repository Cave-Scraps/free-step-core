package com.cavescrapes.fscore.luggage.entity;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(
        name = "luggage",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_luggage_reference_code",
                columnNames = "reference_code"
        )
)
public class Luggage {

    public enum CancellationReasonCode {
        CUSTOMER_UNAVAILABLE,
        CUSTOMER_REFUSED_HANDOFF,
        PICKUP_LOCATION_INACCESSIBLE,
        BOOKING_MISMATCH,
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

    @Column(name = "reference_code", nullable = false, length = 64)
    private String referenceCode;

    @Column(name = "customer_id", nullable = false)
    private UUID customerId;

    @Column(name = "pickup_location_ref", nullable = false, length = 255)
    private String pickupLocationRef;

    @Column(name = "dropoff_location_ref", nullable = false, length = 255)
    private String dropoffLocationRef;

    @Column(name = "scheduled_pickup_time")
    private Instant scheduledPickupTime;

    @Column(name = "estimated_pickup_time")
    private Instant estimatedPickupTime;

    @Column(name = "scheduled_delivery_time")
    private Instant scheduledDeliveryTime;

    @Column(name = "actual_delivery_time")
    private Instant actualDeliveryTime;

    @Column(name = "piece_count", nullable = false)
    private int pieceCount;

    @Column(name = "estimated_total_kg", nullable = false, precision = 10, scale = 3)
    private BigDecimal estimatedTotalKg;

    @Column(name = "verified_total_kg", precision = 10, scale = 3)
    private BigDecimal verifiedTotalKg;

    @Column(name = "verified_piece_count")
    private Integer verifiedPieceCount;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "cancellation_reason_code", length = 40)
    private CancellationReasonCode cancellationReasonCode;

    @Column(name = "cancellation_reason", length = 1000)
    private String cancellationReason;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @OneToMany(mappedBy = "luggage", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<LuggagePiece> pieces = new ArrayList<>();

    @OneToOne(mappedBy = "luggage", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    private LuggagePayment payment;

    @OneToMany(mappedBy = "luggage", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<LuggageAssignment> assignments = new ArrayList<>();

    protected Luggage() {
    }

    public Luggage(
            String referenceCode,
            UUID customerId,
            String pickupLocationRef,
            String dropoffLocationRef,
            int pieceCount,
            BigDecimal estimatedTotalKg,
            BigDecimal verifiedTotalKg
    ) {
        this(
                referenceCode,
                customerId,
                pickupLocationRef,
                dropoffLocationRef,
                null,
                null,
                null,
                null,
                pieceCount,
                estimatedTotalKg,
                verifiedTotalKg
        );
    }

    public Luggage(
            String referenceCode,
            UUID customerId,
            String pickupLocationRef,
            String dropoffLocationRef,
            Instant scheduledPickupTime,
            Instant estimatedPickupTime,
            Instant scheduledDeliveryTime,
            Instant actualDeliveryTime,
            int pieceCount,
            BigDecimal estimatedTotalKg,
            BigDecimal verifiedTotalKg
    ) {
        this.referenceCode = requireNonBlank(referenceCode, "referenceCode");
        this.customerId = Objects.requireNonNull(customerId, "customerId must not be null");
        this.pickupLocationRef = requireNonBlank(pickupLocationRef, "pickupLocationRef");
        this.dropoffLocationRef = requireNonBlank(dropoffLocationRef, "dropoffLocationRef");
        if (scheduledPickupTime != null && scheduledDeliveryTime != null
                && !scheduledDeliveryTime.isAfter(scheduledPickupTime)) {
            throw new IllegalArgumentException(
                    "scheduledDeliveryTime must be after scheduledPickupTime");
        }
        this.scheduledPickupTime = scheduledPickupTime;
        this.estimatedPickupTime = estimatedPickupTime;
        this.scheduledDeliveryTime = scheduledDeliveryTime;
        this.actualDeliveryTime = actualDeliveryTime;
        if (pieceCount < 1) {
            throw new IllegalArgumentException("pieceCount must be positive");
        }
        this.pieceCount = pieceCount;
        this.estimatedTotalKg = requireNonNegative(estimatedTotalKg, "estimatedTotalKg");
        this.verifiedTotalKg = verifiedTotalKg == null
                ? null
                : requireNonNegative(verifiedTotalKg, "verifiedTotalKg");
    }

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now();
        if (createdAt == null) {
            createdAt = now;
        }
        updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = Instant.now();
    }

    private static BigDecimal requireNonNegative(BigDecimal value, String name) {
        Objects.requireNonNull(value, name + " must not be null");
        if (value.signum() < 0) {
            throw new IllegalArgumentException(name + " must not be negative");
        }
        return value;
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

    public String getReferenceCode() {
        return referenceCode;
    }

    public UUID getCustomerId() {
        return customerId;
    }

    public String getPickupLocationRef() {
        return pickupLocationRef;
    }

    public String getDropoffLocationRef() {
        return dropoffLocationRef;
    }

    public void updateDropoffLocationRef(String dropoffLocationRef) {
        if (actualDeliveryTime != null) {
            throw new IllegalStateException("A delivered booking cannot change its dropoff location");
        }
        this.dropoffLocationRef = requireNonBlank(dropoffLocationRef, "dropoffLocationRef");
        if (this.dropoffLocationRef.length() > 255) {
            throw new IllegalArgumentException("dropoffLocationRef must not exceed 255 characters");
        }
    }

    public Instant getScheduledPickupTime() {
        return scheduledPickupTime;
    }

    public Instant getEstimatedPickupTime() {
        return estimatedPickupTime;
    }

    public Instant getScheduledDeliveryTime() {
        return scheduledDeliveryTime;
    }

    public Instant getActualDeliveryTime() {
        return actualDeliveryTime;
    }

    public void updateEstimatedPickupTime(Instant estimatedPickupTime) {
        this.estimatedPickupTime = Objects.requireNonNull(
                estimatedPickupTime, "estimatedPickupTime must not be null");
    }

    public void recordActualDeliveryTime(Instant actualDeliveryTime) {
        this.actualDeliveryTime = Objects.requireNonNull(
                actualDeliveryTime, "actualDeliveryTime must not be null");
    }

    public void recordPickupVerification(int verifiedPieceCount, BigDecimal verifiedTotalKg) {
        if (verifiedPieceCount < 1) {
            throw new IllegalArgumentException("verifiedPieceCount must be positive");
        }
        this.verifiedPieceCount = verifiedPieceCount;
        this.verifiedTotalKg = requireNonNegative(verifiedTotalKg, "verifiedTotalKg");
    }

    public void cancel(
            CancellationReasonCode reasonCode,
            String reason,
            Instant cancelledAt
    ) {
        if (isCancelled()) {
            throw new IllegalStateException("Luggage booking is already cancelled");
        }
        this.cancellationReasonCode = Objects.requireNonNull(reasonCode, "reasonCode must not be null");
        this.cancellationReason = requireNonBlank(reason, "reason");
        if (this.cancellationReason.length() > 1000) {
            throw new IllegalArgumentException("reason must not exceed 1000 characters");
        }
        this.cancelledAt = Objects.requireNonNull(cancelledAt, "cancelledAt must not be null");
    }

    public boolean isCancelled() {
        return cancelledAt != null;
    }

    public Instant getCancelledAt() {
        return cancelledAt;
    }

    public CancellationReasonCode getCancellationReasonCode() {
        return cancellationReasonCode;
    }

    public String getCancellationReason() {
        return cancellationReason;
    }

    public int getPieceCount() {
        return pieceCount;
    }

    public BigDecimal getEstimatedTotalKg() {
        return estimatedTotalKg;
    }

    public BigDecimal getVerifiedTotalKg() {
        return verifiedTotalKg;
    }

    public Integer getVerifiedPieceCount() {
        return verifiedPieceCount;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public List<LuggagePiece> getPieces() {
        return List.copyOf(pieces);
    }

    public LuggagePayment getPayment() {
        return payment;
    }

    public List<LuggageAssignment> getAssignments() {
        return List.copyOf(assignments);
    }
}
