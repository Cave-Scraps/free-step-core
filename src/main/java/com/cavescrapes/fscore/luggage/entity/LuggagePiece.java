package com.cavescrapes.fscore.luggage.entity;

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
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(
        name = "luggage_pieces",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_luggage_pieces_luggage_piece_number",
                columnNames = {"luggage_id", "piece_number"}
        )
)
public class LuggagePiece {

    public enum PieceType {
        CABIN_BAG,
        CHECKED_BAG,
        BACKPACK,
        LAUNDRY_BAG,
        OTHER
    }

    public enum ServiceType {
        STORAGE_CONCIERGE_TRANSFER,
        EXPRESS_LAUNDRY
    }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "luggage_id", nullable = false)
    private Luggage luggage;

    @Column(name = "piece_number", nullable = false)
    private int pieceNumber;

    @Enumerated(EnumType.STRING)
    @Column(name = "piece_type", nullable = false, length = 32)
    private PieceType pieceType;

    @Enumerated(EnumType.STRING)
    @Column(name = "service_type", nullable = false, length = 40)
    private ServiceType serviceType;

    @Column(name = "seal_tag_code", length = 128)
    private String sealTagCode;

    @Column(name = "description", length = 1000)
    private String description;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "image_urls", nullable = false, columnDefinition = "jsonb")
    private List<String> imageUrls = new ArrayList<>();

    @Column(name = "estimated_weight_kg", precision = 8, scale = 3)
    private BigDecimal estimatedWeightKg;

    @Column(name = "verified_weight_kg", precision = 8, scale = 3)
    private BigDecimal verifiedWeightKg;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected LuggagePiece() {
    }

    public LuggagePiece(
            Luggage luggage,
            int pieceNumber,
            PieceType pieceType,
            ServiceType serviceType,
            String sealTagCode,
            String description,
            List<String> imageUrls,
            BigDecimal estimatedWeightKg,
            BigDecimal verifiedWeightKg
    ) {
        this.luggage = Objects.requireNonNull(luggage, "luggage must not be null");
        if (pieceNumber < 1) {
            throw new IllegalArgumentException("pieceNumber must be positive");
        }
        this.pieceNumber = pieceNumber;
        this.pieceType = Objects.requireNonNull(pieceType, "pieceType must not be null");
        this.serviceType = Objects.requireNonNull(serviceType, "serviceType must not be null");
        this.sealTagCode = normalizeOptional(sealTagCode);
        this.description = normalizeOptional(description);
        setImageUrls(imageUrls);
        this.estimatedWeightKg = nonNegativeOrNull(estimatedWeightKg, "estimatedWeightKg");
        this.verifiedWeightKg = nonNegativeOrNull(verifiedWeightKg, "verifiedWeightKg");
    }

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }

    private static BigDecimal nonNegativeOrNull(BigDecimal value, String name) {
        if (value != null && value.signum() < 0) {
            throw new IllegalArgumentException(name + " must not be negative");
        }
        return value;
    }

    private static String normalizeOptional(String value) {
        if (value == null) {
            return null;
        }
        String normalized = value.trim();
        return normalized.isEmpty() ? null : normalized;
    }

    public void setImageUrls(List<String> imageUrls) {
        this.imageUrls = imageUrls == null ? new ArrayList<>() : new ArrayList<>(imageUrls);
    }

    public UUID getId() {
        return id;
    }

    public Luggage getLuggage() {
        return luggage;
    }

    public int getPieceNumber() {
        return pieceNumber;
    }

    public PieceType getPieceType() {
        return pieceType;
    }

    public ServiceType getServiceType() {
        return serviceType;
    }

    public String getSealTagCode() {
        return sealTagCode;
    }

    public String getDescription() {
        return description;
    }

    public List<String> getImageUrls() {
        return List.copyOf(imageUrls);
    }

    public BigDecimal getEstimatedWeightKg() {
        return estimatedWeightKg;
    }

    public BigDecimal getVerifiedWeightKg() {
        return verifiedWeightKg;
    }

    public void recordVerifiedWeight(BigDecimal verifiedWeightKg) {
        this.verifiedWeightKg = nonNegativeOrNull(
                Objects.requireNonNull(verifiedWeightKg, "verifiedWeightKg must not be null"),
                "verifiedWeightKg");
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
