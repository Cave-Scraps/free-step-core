package com.cavescrapes.fscore.luggage.entity;

import com.cavescrapes.fscore.luggage.entity.LuggagePiece.PieceType;
import com.cavescrapes.fscore.luggage.entity.LuggagePiece.ServiceType;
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
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(
        name = "pickup_verified_pieces",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_pickup_verified_piece_record",
                        columnNames = {"pickup_completion_id", "record_number"}
                ),
                @UniqueConstraint(
                        name = "uk_pickup_verified_piece_booked_piece",
                        columnNames = {"pickup_completion_id", "booked_piece_id"}
                )
        }
)
public class PickupVerifiedPiece {

    public enum InventoryStatus {
        COLLECTED,
        NOT_COLLECTED,
        ADDITIONAL
    }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "pickup_completion_id", nullable = false)
    private PickupCompletion pickupCompletion;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "booked_piece_id")
    private LuggagePiece bookedPiece;

    @Column(name = "record_number", nullable = false)
    private int recordNumber;

    @Column(name = "actual_piece_number")
    private Integer actualPieceNumber;

    @Enumerated(EnumType.STRING)
    @Column(name = "inventory_status", nullable = false, length = 32)
    private InventoryStatus inventoryStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "piece_type", length = 32)
    private PieceType pieceType;

    @Enumerated(EnumType.STRING)
    @Column(name = "service_type", length = 40)
    private ServiceType serviceType;

    @Column(name = "description", length = 1000)
    private String description;

    @Column(name = "actual_weight_kg", precision = 8, scale = 3)
    private BigDecimal actualWeightKg;

    @Column(name = "seal_tag_code", length = 128)
    private String sealTagCode;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "photo_refs", nullable = false, columnDefinition = "jsonb")
    private List<String> photoRefs = new ArrayList<>();

    protected PickupVerifiedPiece() {
    }

    private PickupVerifiedPiece(
            LuggagePiece bookedPiece,
            int recordNumber,
            Integer actualPieceNumber,
            InventoryStatus inventoryStatus,
            PieceType pieceType,
            ServiceType serviceType,
            String description,
            BigDecimal actualWeightKg,
            String sealTagCode,
            List<String> photoRefs
    ) {
        if (recordNumber < 1) {
            throw new IllegalArgumentException("recordNumber must be positive");
        }
        if (actualPieceNumber != null && actualPieceNumber < 1) {
            throw new IllegalArgumentException("actualPieceNumber must be positive");
        }
        this.bookedPiece = bookedPiece;
        this.recordNumber = recordNumber;
        this.actualPieceNumber = actualPieceNumber;
        this.inventoryStatus = Objects.requireNonNull(inventoryStatus, "inventoryStatus must not be null");
        this.pieceType = pieceType;
        this.serviceType = serviceType;
        this.description = normalizeOptional(description);
        this.actualWeightKg = actualWeightKg;
        this.sealTagCode = normalizeOptional(sealTagCode);
        this.photoRefs = photoRefs == null ? new ArrayList<>() : new ArrayList<>(photoRefs);
        if (inventoryStatus == InventoryStatus.NOT_COLLECTED) {
            if (bookedPiece == null || actualPieceNumber != null || pieceType != null
                    || serviceType != null || actualWeightKg != null || sealTagCode != null
                    || !this.photoRefs.isEmpty()) {
                throw new IllegalArgumentException("A not-collected record can only reference a booked piece");
            }
        } else if (pieceType == null || serviceType == null || actualWeightKg == null
                || actualWeightKg.signum() <= 0 || this.sealTagCode == null || this.photoRefs.isEmpty()) {
            throw new IllegalArgumentException("Collected pieces require verified details and evidence");
        }
        if (inventoryStatus == InventoryStatus.ADDITIONAL && bookedPiece != null) {
            throw new IllegalArgumentException("An additional piece cannot reference a booked piece");
        }
        if (inventoryStatus == InventoryStatus.COLLECTED && bookedPiece == null) {
            throw new IllegalArgumentException("A collected booked piece must reference its estimate");
        }
    }

    public static PickupVerifiedPiece collected(
            LuggagePiece bookedPiece,
            int recordNumber,
            int actualPieceNumber,
            PieceType pieceType,
            ServiceType serviceType,
            String description,
            BigDecimal actualWeightKg,
            String sealTagCode,
            List<String> photoRefs
    ) {
        InventoryStatus status = bookedPiece == null
                ? InventoryStatus.ADDITIONAL
                : InventoryStatus.COLLECTED;
        return new PickupVerifiedPiece(
                bookedPiece, recordNumber, actualPieceNumber, status,
                pieceType, serviceType, description, actualWeightKg, sealTagCode, photoRefs);
    }

    public static PickupVerifiedPiece notCollected(LuggagePiece bookedPiece, int recordNumber) {
        return new PickupVerifiedPiece(
                Objects.requireNonNull(bookedPiece, "bookedPiece must not be null"),
                recordNumber,
                null,
                InventoryStatus.NOT_COLLECTED,
                null,
                null,
                null,
                null,
                null,
                List.of()
        );
    }

    void attachTo(PickupCompletion pickupCompletion) {
        if (this.pickupCompletion != null) {
            throw new IllegalStateException("piece is already attached to a pickup completion");
        }
        this.pickupCompletion = Objects.requireNonNull(
                pickupCompletion, "pickupCompletion must not be null");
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

    public LuggagePiece getBookedPiece() {
        return bookedPiece;
    }

    public int getRecordNumber() {
        return recordNumber;
    }

    public Integer getActualPieceNumber() {
        return actualPieceNumber;
    }

    public InventoryStatus getInventoryStatus() {
        return inventoryStatus;
    }

    public PieceType getPieceType() {
        return pieceType;
    }

    public ServiceType getServiceType() {
        return serviceType;
    }

    public String getDescription() {
        return description;
    }

    public BigDecimal getActualWeightKg() {
        return actualWeightKg;
    }

    public String getSealTagCode() {
        return sealTagCode;
    }

    public List<String> getPhotoRefs() {
        return List.copyOf(photoRefs);
    }
}
