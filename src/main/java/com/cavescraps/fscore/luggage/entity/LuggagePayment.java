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
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "luggage_payment")
public class LuggagePayment {

    public enum PaymentStatus {
        PENDING,
        AUTHORIZED,
        CAPTURED,
        REFUNDED,
        FAILED
    }

    public enum AdjustmentStatus {
        NONE,
        PENDING_APPROVAL,
        APPROVED,
        DECLINED
    }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "luggage_id", nullable = false, unique = true)
    private Luggage luggage;

    @Column(name = "payment_reference_id", length = 255, unique = true)
    private String paymentReferenceId;

    @Column(name = "currency", nullable = false, length = 3)
    private String currency;

    @Column(name = "quoted_amount_minor", nullable = false)
    private long quotedAmountMinor;

    @Column(name = "service_amount_minor")
    private Long serviceAmountMinor;

    @Column(name = "verified_amount_minor")
    private Long verifiedAmountMinor;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_status", nullable = false, length = 32)
    private PaymentStatus paymentStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "adjustment_status", nullable = false, length = 32)
    private AdjustmentStatus adjustmentStatus;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected LuggagePayment() {
    }

    public LuggagePayment(
            Luggage luggage,
            String paymentReferenceId,
            String currency,
            long quotedAmountMinor,
            Long verifiedAmountMinor,
            PaymentStatus paymentStatus,
            AdjustmentStatus adjustmentStatus
    ) {
        this.luggage = Objects.requireNonNull(luggage, "luggage must not be null");
        this.paymentReferenceId = normalizeOptional(paymentReferenceId);
        this.currency = requireCurrency(currency);
        if (quotedAmountMinor < 0) {
            throw new IllegalArgumentException("quotedAmountMinor must not be negative");
        }
        if (verifiedAmountMinor != null && verifiedAmountMinor < 0) {
            throw new IllegalArgumentException("verifiedAmountMinor must not be negative");
        }
        this.quotedAmountMinor = quotedAmountMinor;
        this.verifiedAmountMinor = verifiedAmountMinor;
        this.paymentStatus = Objects.requireNonNull(paymentStatus, "paymentStatus must not be null");
        this.adjustmentStatus = Objects.requireNonNull(adjustmentStatus, "adjustmentStatus must not be null");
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

    private static String requireCurrency(String currency) {
        Objects.requireNonNull(currency, "currency must not be null");
        String normalized = currency.trim().toUpperCase(java.util.Locale.ROOT);
        if (!normalized.matches("[A-Z]{3}")) {
            throw new IllegalArgumentException("currency must be a three-letter ISO code");
        }
        return normalized;
    }

    private static String normalizeOptional(String value) {
        if (value == null) {
            return null;
        }
        String normalized = value.trim();
        return normalized.isEmpty() ? null : normalized;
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

    public String getPaymentReferenceId() {
        return paymentReferenceId;
    }

    public String getCurrency() {
        return currency;
    }

    public long getQuotedAmountMinor() {
        return quotedAmountMinor;
    }

    public Long getVerifiedAmountMinor() {
        return verifiedAmountMinor;
    }

    public Long getServiceAmountMinor() {
        return serviceAmountMinor;
    }

    public void recordServiceAmountMinor(long serviceAmountMinor) {
        if (serviceAmountMinor < 0) {
            throw new IllegalArgumentException("serviceAmountMinor must not be negative");
        }
        this.serviceAmountMinor = serviceAmountMinor;
    }

    public PaymentStatus getPaymentStatus() {
        return paymentStatus;
    }

    public AdjustmentStatus getAdjustmentStatus() {
        return adjustmentStatus;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
