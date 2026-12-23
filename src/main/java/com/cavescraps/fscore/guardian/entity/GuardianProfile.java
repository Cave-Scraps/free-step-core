package com.cavescraps.fscore.guardian.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "guardians")
public class GuardianProfile {

    public enum ApprovalStatus {
        PENDING_APPROVAL,
        APPROVED,
        REJECTED
    }

    @Id
    @Column(name = "guardian_id", nullable = false, updatable = false)
    private UUID guardianId;

    @Enumerated(EnumType.STRING)
    @Column(name = "approval_status", nullable = false, length = 32)
    private ApprovalStatus approvalStatus;

    @Column(name = "average_rating", precision = 3, scale = 2)
    private BigDecimal averageRating;

    @Column(name = "rating_count", nullable = false)
    private long ratingCount;

    @Column(name = "reviewed_by")
    private UUID reviewedBy;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected GuardianProfile() {
    }

    public GuardianProfile(UUID guardianId) {
        this.guardianId = Objects.requireNonNull(guardianId, "guardianId must not be null");
        this.approvalStatus = ApprovalStatus.PENDING_APPROVAL;
        this.ratingCount = 0;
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

    public void decideApproval(ApprovalStatus decision, UUID reviewerId, Instant reviewedAt) {
        if (approvalStatus != ApprovalStatus.PENDING_APPROVAL) {
            throw new IllegalStateException("Only pending Guardian profiles can be reviewed");
        }
        if (decision != ApprovalStatus.APPROVED && decision != ApprovalStatus.REJECTED) {
            throw new IllegalArgumentException("Approval decision must be APPROVED or REJECTED");
        }
        this.approvalStatus = decision;
        this.reviewedBy = Objects.requireNonNull(reviewerId, "reviewerId must not be null");
        this.reviewedAt = Objects.requireNonNull(reviewedAt, "reviewedAt must not be null");
    }

    public UUID getGuardianId() {
        return guardianId;
    }

    public ApprovalStatus getApprovalStatus() {
        return approvalStatus;
    }

    public BigDecimal getAverageRating() {
        return averageRating;
    }

    public long getRatingCount() {
        return ratingCount;
    }

    public UUID getReviewedBy() {
        return reviewedBy;
    }

    public Instant getReviewedAt() {
        return reviewedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
