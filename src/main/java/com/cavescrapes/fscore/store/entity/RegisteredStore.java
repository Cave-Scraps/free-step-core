package com.cavescrapes.fscore.store.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "registered_stores")
public class RegisteredStore {

    public enum ApprovalStatus {
        PENDING,
        APPROVED,
        REJECTED
    }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "store_name", nullable = false, length = 255)
    private String storeName;

    @Column(name = "address", length = 1000)
    private String address;

    @Column(name = "latitude", nullable = false, precision = 10, scale = 7)
    private BigDecimal latitude;

    @Column(name = "longitude", nullable = false, precision = 10, scale = 7)
    private BigDecimal longitude;

    @Column(name = "manager_name", nullable = false, length = 255)
    private String managerName;

    @Column(name = "manager_phone", nullable = false, length = 32)
    private String managerPhone;

    @Column(name = "submitted_by_user_id", nullable = false)
    private UUID submittedByUserId;

    @Enumerated(EnumType.STRING)
    @Column(name = "approval_status", nullable = false, length = 24)
    private ApprovalStatus approvalStatus;

    @Column(name = "submitted_at", nullable = false, updatable = false)
    private Instant submittedAt;

    protected RegisteredStore() {
    }

    public RegisteredStore(
            String storeName,
            String address,
            BigDecimal latitude,
            BigDecimal longitude,
            String managerName,
            String managerPhone,
            UUID submittedByUserId,
            Instant submittedAt
    ) {
        this.storeName = requireNonBlank(storeName, "storeName");
        this.address = normalizeOptional(address);
        this.latitude = Objects.requireNonNull(latitude, "latitude must not be null");
        this.longitude = Objects.requireNonNull(longitude, "longitude must not be null");
        this.managerName = requireNonBlank(managerName, "managerName");
        this.managerPhone = requireNonBlank(managerPhone, "managerPhone");
        this.submittedByUserId = Objects.requireNonNull(
                submittedByUserId, "submittedByUserId must not be null");
        this.approvalStatus = ApprovalStatus.PENDING;
        this.submittedAt = Objects.requireNonNull(submittedAt, "submittedAt must not be null");
    }

    private static String requireNonBlank(String value, String name) {
        Objects.requireNonNull(value, name + " must not be null");
        String normalized = value.trim();
        if (normalized.isEmpty()) {
            throw new IllegalArgumentException(name + " must not be blank");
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

    public String getStoreName() {
        return storeName;
    }

    public String getAddress() {
        return address;
    }

    public BigDecimal getLatitude() {
        return latitude;
    }

    public BigDecimal getLongitude() {
        return longitude;
    }

    public String getManagerName() {
        return managerName;
    }

    public String getManagerPhone() {
        return managerPhone;
    }

    public UUID getSubmittedByUserId() {
        return submittedByUserId;
    }

    public ApprovalStatus getApprovalStatus() {
        return approvalStatus;
    }

    public Instant getSubmittedAt() {
        return submittedAt;
    }
}
