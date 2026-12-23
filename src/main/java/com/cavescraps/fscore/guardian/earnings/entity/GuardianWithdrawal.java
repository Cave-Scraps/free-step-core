package com.cavescraps.fscore.guardian.earnings.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "guardian_withdrawal_requests")
public class GuardianWithdrawal {

    public enum Status {
        PENDING_ADMIN,
        APPROVED,
        PAID,
        REJECTED
    }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    @Column(name = "guardian_id", nullable = false, updatable = false)
    private UUID guardianId;

    @Column(name = "amount_minor", nullable = false, updatable = false)
    private long amountMinor;

    @Column(name = "currency", nullable = false, length = 3, updatable = false)
    private String currency;

    @Column(name = "account_holder_name", length = 120, updatable = false)
    private String accountHolderName;

    @Column(name = "account_number", length = 18, updatable = false)
    private String accountNumber;

    @Column(name = "ifsc_code", length = 11, updatable = false)
    private String ifscCode;

    @Column(name = "upi_id", length = 320, updatable = false)
    private String upiId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    private Status status;

    @Column(name = "requested_at", nullable = false, updatable = false)
    private Instant requestedAt;

    protected GuardianWithdrawal() {
    }

    public GuardianWithdrawal(
            UUID guardianId,
            long amountMinor,
            String currency,
            String accountHolderName,
            String accountNumber,
            String ifscCode,
            String upiId,
            Instant requestedAt
    ) {
        this.guardianId = Objects.requireNonNull(guardianId, "guardianId must not be null");
        if (amountMinor <= 0) {
            throw new IllegalArgumentException("amountMinor must be positive");
        }
        this.amountMinor = amountMinor;
        this.currency = requireCurrency(currency);
        this.accountHolderName = normalizeOptional(accountHolderName);
        this.accountNumber = normalizeOptional(accountNumber);
        this.ifscCode = normalizeOptional(ifscCode);
        if (this.ifscCode != null) {
            this.ifscCode = this.ifscCode.toUpperCase(Locale.ROOT);
        }
        this.upiId = normalizeOptional(upiId);
        validateDestination();
        this.status = Status.PENDING_ADMIN;
        this.requestedAt = Objects.requireNonNull(requestedAt, "requestedAt must not be null");
    }

    public void approve() {
        transition(Status.PENDING_ADMIN, Status.APPROVED);
    }

    public void markPaid() {
        transition(Status.APPROVED, Status.PAID);
    }

    public void reject() {
        if (status != Status.PENDING_ADMIN && status != Status.APPROVED) {
            throw new IllegalStateException("Only pending or approved withdrawals can be rejected");
        }
        status = Status.REJECTED;
    }

    private void transition(Status expected, Status next) {
        if (status != expected) {
            throw new IllegalStateException("Withdrawal status must be " + expected + " to transition to " + next);
        }
        status = next;
    }

    private void validateDestination() {
        boolean hasBankAccount = accountHolderName != null || accountNumber != null || ifscCode != null;
        boolean completeBankAccount = accountHolderName != null && accountNumber != null && ifscCode != null;
        if (hasBankAccount && !completeBankAccount) {
            throw new IllegalArgumentException("All bank account details are required together");
        }
        if (!completeBankAccount && upiId == null) {
            throw new IllegalArgumentException("Bank account details or a UPI ID is required");
        }
    }

    private static String requireCurrency(String currency) {
        Objects.requireNonNull(currency, "currency must not be null");
        String normalized = currency.trim().toUpperCase(Locale.ROOT);
        if (!normalized.matches("[A-Z]{3}")) {
            throw new IllegalArgumentException("currency must be a three-letter code");
        }
        return normalized;
    }

    private static String normalizeOptional(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    public UUID getId() {
        return id;
    }

    public UUID getGuardianId() {
        return guardianId;
    }

    public long getAmountMinor() {
        return amountMinor;
    }

    public String getCurrency() {
        return currency;
    }

    public String getAccountHolderName() {
        return accountHolderName;
    }

    public String getAccountNumber() {
        return accountNumber;
    }

    public String getIfscCode() {
        return ifscCode;
    }

    public String getUpiId() {
        return upiId;
    }

    public Status getStatus() {
        return status;
    }

    public Instant getRequestedAt() {
        return requestedAt;
    }

    public boolean hasBankAccount() {
        return accountNumber != null;
    }

    public boolean hasUpiId() {
        return upiId != null;
    }
}
