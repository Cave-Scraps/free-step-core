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
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(
        name = "customer_acknowledgments",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_customer_ack_assignment_stage_quote",
                columnNames = {"assignment_id", "stage", "quote_version"}
        )
)
public class CustomerAcknowledgment {

    public enum Stage {
        PICKUP,
        DELIVERY
    }

    public enum Status {
        PENDING,
        ACCEPTED,
        REJECTED
    }

    public enum PaymentTiming {
        PAY_NOW,
        PAY_ON_DROP
    }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "assignment_id", nullable = false)
    private LuggageAssignment assignment;

    @Enumerated(EnumType.STRING)
    @Column(name = "stage", nullable = false, length = 16)
    private Stage stage;

    @Column(name = "quote_version", nullable = false)
    private long quoteVersion;

    @Column(name = "quoted_amount_minor", nullable = false)
    private long quotedAmountMinor;

    @Column(name = "currency", nullable = false, length = 3)
    private String currency;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private Status status;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_timing", length = 16)
    private PaymentTiming paymentTiming;

    @Column(name = "responded_at")
    private Instant respondedAt;

    protected CustomerAcknowledgment() {
    }

    public CustomerAcknowledgment(
            LuggageAssignment assignment,
            Stage stage,
            long quoteVersion,
            long quotedAmountMinor,
            String currency
    ) {
        this.assignment = Objects.requireNonNull(assignment, "assignment must not be null");
        this.stage = Objects.requireNonNull(stage, "stage must not be null");
        if (quoteVersion < 1 || quotedAmountMinor < 0) {
            throw new IllegalArgumentException("A valid quote version and amount are required");
        }
        this.quoteVersion = quoteVersion;
        this.quotedAmountMinor = quotedAmountMinor;
        this.currency = Objects.requireNonNull(currency, "currency must not be null");
        this.status = Status.PENDING;
    }

    public void accept(PaymentTiming paymentTiming, Instant respondedAt) {
        if (status != Status.PENDING) {
            throw new IllegalStateException("Only a pending acknowledgment can be accepted");
        }
        this.paymentTiming = Objects.requireNonNull(paymentTiming, "paymentTiming must not be null");
        this.respondedAt = Objects.requireNonNull(respondedAt, "respondedAt must not be null");
        this.status = Status.ACCEPTED;
    }

    public void reject(Instant respondedAt) {
        if (status != Status.PENDING) {
            throw new IllegalStateException("Only a pending acknowledgment can be rejected");
        }
        this.respondedAt = Objects.requireNonNull(respondedAt, "respondedAt must not be null");
        this.status = Status.REJECTED;
    }

    public UUID getId() {
        return id;
    }

    public LuggageAssignment getAssignment() {
        return assignment;
    }

    public Stage getStage() {
        return stage;
    }

    public long getQuoteVersion() {
        return quoteVersion;
    }

    public long getQuotedAmountMinor() {
        return quotedAmountMinor;
    }

    public String getCurrency() {
        return currency;
    }

    public Status getStatus() {
        return status;
    }

    public PaymentTiming getPaymentTiming() {
        return paymentTiming;
    }

    public Instant getRespondedAt() {
        return respondedAt;
    }
}
