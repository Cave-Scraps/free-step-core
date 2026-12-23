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
import java.util.LinkedHashMap;
import java.util.Map;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "luggage_payment")
public class LuggagePayment {

    public static final String SERVICE_FEES_ATTRIBUTE = "serviceFees";

    public enum PaymentStatus {
        PENDING,
        AUTHORIZED,
        CAPTURED,
        REFUNDED,
        FAILED,
        NOT_REQUIRED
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

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "payment_json", columnDefinition = "jsonb")
    private Map<String, Long> paymentJson;

    @Column(name = "verified_amount_minor")
    private Long verifiedAmountMinor;

    @Column(name = "pricing_version", nullable = false)
    private long pricingVersion;

    @Column(name = "provider_order_id", length = 255)
    private String providerOrderId;

    @Column(name = "provider_payment_id", length = 255)
    private String providerPaymentId;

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

    public LuggagePayment(
            Luggage luggage,
            String paymentReferenceId,
            String currency,
            Map<String, Long> paymentJson,
            Long verifiedAmountMinor,
            PaymentStatus paymentStatus,
            AdjustmentStatus adjustmentStatus
    ) {
        this(
                luggage,
                paymentReferenceId,
                currency,
                0L,
                verifiedAmountMinor,
                paymentStatus,
                adjustmentStatus
        );
        recordPaymentJson(paymentJson);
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

    public Map<String, Long> getPaymentJson() {
        return paymentJson == null ? null : Map.copyOf(paymentJson);
    }

    public Long getServiceFeesMinor() {
        return paymentJson == null ? null : paymentJson.get(SERVICE_FEES_ATTRIBUTE);
    }

    public long getPricingVersion() {
        return pricingVersion;
    }

    public String getProviderOrderId() {
        return providerOrderId;
    }

    public String getProviderPaymentId() {
        return providerPaymentId;
    }

    public void recordPaymentJson(Map<String, Long> paymentJson) {
        Objects.requireNonNull(paymentJson, "paymentJson must not be null");
        LinkedHashMap<String, Long> copy = new LinkedHashMap<>();
        long totalAmountMinor = 0;
        for (Map.Entry<String, Long> entry : paymentJson.entrySet()) {
            String attribute = Objects.requireNonNull(entry.getKey(), "payment attribute must not be null").trim();
            Long amountMinor = Objects.requireNonNull(entry.getValue(), "payment amount must not be null");
            if (attribute.isEmpty()) {
                throw new IllegalArgumentException("payment attribute must not be blank");
            }
            if (amountMinor < 0 && SERVICE_FEES_ATTRIBUTE.equals(attribute)) {
                throw new IllegalArgumentException("serviceFees must not be negative");
            }
            if (copy.putIfAbsent(attribute, amountMinor) != null) {
                throw new IllegalArgumentException("Duplicate payment attribute: " + attribute);
            }
            totalAmountMinor = Math.addExact(totalAmountMinor, amountMinor);
        }
        if (totalAmountMinor < 0) {
            throw new IllegalArgumentException("Payment breakdown total must not be negative");
        }
        if (this.paymentJson != null && this.paymentJson.equals(copy)) {
            return;
        }
        if (paymentStatus == PaymentStatus.CAPTURED) {
            throw new IllegalStateException("A captured payment quote cannot be changed");
        }
        this.paymentJson = copy;
        this.quotedAmountMinor = totalAmountMinor;
        this.pricingVersion = Math.addExact(this.pricingVersion, 1);
        this.paymentStatus = totalAmountMinor == 0 ? PaymentStatus.NOT_REQUIRED : PaymentStatus.PENDING;
        this.providerOrderId = null;
        this.providerPaymentId = null;
    }

    public void recordProviderOrder(String providerOrderId, long amountMinor, String currency) {
        String normalizedOrderId = normalizeOptional(providerOrderId);
        if (normalizedOrderId == null) {
            throw new IllegalArgumentException("providerOrderId must not be blank");
        }
        if (amountMinor != quotedAmountMinor || !this.currency.equals(requireCurrency(currency))) {
            throw new IllegalArgumentException("Payment order must match the current quote");
        }
        if (paymentStatus == PaymentStatus.CAPTURED) {
            throw new IllegalStateException("A captured payment cannot be replaced");
        }
        this.providerOrderId = normalizedOrderId;
        this.providerPaymentId = null;
        this.paymentStatus = PaymentStatus.PENDING;
    }

    public void recordProviderVerification(
            String orderId,
            String paymentId,
            String providerStatus,
            long amountMinor,
            String currency
    ) {
        if (providerOrderId == null || !providerOrderId.equals(orderId)) {
            throw new IllegalArgumentException("Verified order does not match the stored payment order");
        }
        if (amountMinor != quotedAmountMinor || !this.currency.equals(requireCurrency(currency))) {
            throw new IllegalArgumentException("Verified payment does not match the current quote");
        }
        this.providerPaymentId = normalizeOptional(paymentId);
        if (this.providerPaymentId == null) {
            throw new IllegalArgumentException("paymentId must not be blank");
        }
        String normalizedStatus = Objects.requireNonNull(providerStatus, "providerStatus must not be null")
                .trim().toUpperCase(java.util.Locale.ROOT);
        if ("SUCCESS".equals(normalizedStatus)) {
            this.paymentStatus = PaymentStatus.CAPTURED;
            this.verifiedAmountMinor = amountMinor;
        } else if ("FAILED".equals(normalizedStatus) || "CANCELLED".equals(normalizedStatus)) {
            this.paymentStatus = PaymentStatus.FAILED;
        } else {
            this.paymentStatus = PaymentStatus.PENDING;
        }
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
