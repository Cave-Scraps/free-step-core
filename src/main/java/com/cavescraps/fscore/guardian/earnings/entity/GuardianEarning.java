package com.cavescraps.fscore.guardian.earnings.entity;

import com.cavescraps.fscore.luggage.entity.Luggage;
import com.cavescraps.fscore.luggage.entity.LuggageAssignment;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "guardian_earnings")
public class GuardianEarning {

    public enum Status {
        PENDING_PRICING,
        PENDING_PAYMENT,
        ACCRUED
    }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "luggage_id", nullable = false, unique = true)
    private Luggage luggage;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "delivery_assignment_id", nullable = false, unique = true)
    private LuggageAssignment deliveryAssignment;

    @Column(name = "guardian_id", nullable = false)
    private UUID guardianId;

    @Column(name = "share_basis_points", nullable = false)
    private int shareBasisPoints;

    @Column(name = "service_fees_amount_minor")
    private Long serviceFeesAmountMinor;

    @Column(name = "currency", length = 3)
    private String currency;

    @Column(name = "earning_amount_minor")
    private Long earningAmountMinor;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    private Status status;

    @Column(name = "recorded_at", nullable = false, updatable = false)
    private Instant recordedAt;

    protected GuardianEarning() {
    }

    public GuardianEarning(
            Luggage luggage,
            LuggageAssignment deliveryAssignment,
            UUID guardianId,
            int shareBasisPoints,
            Long serviceFeesAmountMinor,
            String currency,
            boolean paymentCaptured,
            Instant recordedAt
    ) {
        this.luggage = Objects.requireNonNull(luggage, "luggage must not be null");
        this.deliveryAssignment = Objects.requireNonNull(
                deliveryAssignment, "deliveryAssignment must not be null");
        if (deliveryAssignment.getGuardianId() == null
                || !deliveryAssignment.getGuardianId().equals(guardianId)) {
            throw new IllegalArgumentException("Delivery assignment must belong to the earning Guardian");
        }
        this.guardianId = Objects.requireNonNull(guardianId, "guardianId must not be null");
        if (shareBasisPoints < 0 || shareBasisPoints > 10000) {
            throw new IllegalArgumentException("shareBasisPoints must be between 0 and 10000");
        }
        this.shareBasisPoints = shareBasisPoints;
        this.recordedAt = Objects.requireNonNull(recordedAt, "recordedAt must not be null");
        reconcile(serviceFeesAmountMinor, currency, paymentCaptured);
    }

    public void reconcile(Long serviceFeesAmountMinor, String currency, boolean paymentCaptured) {
        if (status == Status.ACCRUED) {
            if (!Objects.equals(this.serviceFeesAmountMinor, serviceFeesAmountMinor)
                    || !Objects.equals(this.currency, normalizeCurrency(currency))
                    || !paymentCaptured) {
                throw new IllegalStateException("An accrued Guardian earning cannot be changed");
            }
            return;
        }
        if (serviceFeesAmountMinor == null) {
            this.serviceFeesAmountMinor = null;
            this.currency = null;
            this.earningAmountMinor = null;
            this.status = Status.PENDING_PRICING;
            return;
        }
        if (serviceFeesAmountMinor < 0) {
            throw new IllegalArgumentException("serviceFeesAmountMinor must not be negative");
        }
        this.serviceFeesAmountMinor = serviceFeesAmountMinor;
        this.currency = requireCurrency(currency);
        if (!paymentCaptured) {
            this.earningAmountMinor = null;
            this.status = Status.PENDING_PAYMENT;
            return;
        }
        this.earningAmountMinor = calculateEarning(serviceFeesAmountMinor, shareBasisPoints);
        this.status = Status.ACCRUED;
    }

    private static long calculateEarning(long serviceFeesAmountMinor, int shareBasisPoints) {
        return BigDecimal.valueOf(serviceFeesAmountMinor)
                .multiply(BigDecimal.valueOf(shareBasisPoints))
                .divide(BigDecimal.valueOf(10000), 0, RoundingMode.HALF_UP)
                .longValueExact();
    }

    private static String normalizeCurrency(String currency) {
        return currency == null ? null : currency.trim().toUpperCase(java.util.Locale.ROOT);
    }

    private static String requireCurrency(String currency) {
        String normalized = normalizeCurrency(currency);
        if (normalized == null || !normalized.matches("[A-Z]{3}")) {
            throw new IllegalArgumentException("currency must be a three-letter ISO code");
        }
        return normalized;
    }

    public UUID getId() {
        return id;
    }

    public Luggage getLuggage() {
        return luggage;
    }

    public LuggageAssignment getDeliveryAssignment() {
        return deliveryAssignment;
    }

    public UUID getGuardianId() {
        return guardianId;
    }

    public int getShareBasisPoints() {
        return shareBasisPoints;
    }

    public Long getServiceFeesAmountMinor() {
        return serviceFeesAmountMinor;
    }

    public String getCurrency() {
        return currency;
    }

    public Long getEarningAmountMinor() {
        return earningAmountMinor;
    }

    public Status getStatus() {
        return status;
    }

    public Instant getRecordedAt() {
        return recordedAt;
    }
}
