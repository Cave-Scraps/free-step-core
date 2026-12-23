package com.cavescraps.fscore.luggage.entity;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "pickup_completions")
public class PickupCompletion {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "assignment_id", nullable = false, unique = true)
    private LuggageAssignment assignment;

    @Column(name = "customer_acknowledged", nullable = false)
    private boolean customerAcknowledged;

    @Column(name = "quote_version", nullable = false)
    private long quoteVersion;

    @Column(name = "completed_at")
    private Instant completedAt;

    @OneToMany(mappedBy = "pickupCompletion", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<PickupVerifiedPiece> pieces = new ArrayList<>();

    protected PickupCompletion() {
    }

    public PickupCompletion(
            LuggageAssignment assignment,
            long quoteVersion
    ) {
        this.assignment = Objects.requireNonNull(assignment, "assignment must not be null");
        if (quoteVersion < 1) {
            throw new IllegalArgumentException("quoteVersion must be positive");
        }
        this.quoteVersion = quoteVersion;
    }

    public void complete(Instant completedAt) {
        if (this.completedAt != null) {
            throw new IllegalStateException("Pickup is already completed");
        }
        this.customerAcknowledged = true;
        this.completedAt = Objects.requireNonNull(completedAt, "completedAt must not be null");
    }

    public void addPiece(PickupVerifiedPiece piece) {
        PickupVerifiedPiece verifiedPiece = Objects.requireNonNull(piece, "piece must not be null");
        verifiedPiece.attachTo(this);
        pieces.add(verifiedPiece);
    }

    public UUID getId() {
        return id;
    }

    public LuggageAssignment getAssignment() {
        return assignment;
    }

    public boolean isCustomerAcknowledged() {
        return customerAcknowledged;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }

    public long getQuoteVersion() {
        return quoteVersion;
    }

    public List<PickupVerifiedPiece> getPieces() {
        return List.copyOf(pieces);
    }
}
