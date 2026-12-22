package com.cavescrapes.fscore.store.entity;

import com.cavescrapes.fscore.luggage.entity.Luggage;
import com.cavescrapes.fscore.luggage.entity.LuggageAssignment;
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
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "luggage_storage_locations")
public class LuggageStorageLocation {

    public enum LocationType {
        REGISTERED_STORE,
        UNREGISTERED_STORE,
        WITH_GUARDIAN
    }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "luggage_id", nullable = false)
    private Luggage luggage;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "pickup_assignment_id", nullable = false)
    private LuggageAssignment pickupAssignment;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "registered_store_id")
    private RegisteredStore registeredStore;

    @Enumerated(EnumType.STRING)
    @Column(name = "location_type", nullable = false, length = 32)
    private LocationType locationType;

    @Column(name = "place_name", length = 255)
    private String placeName;

    @Column(name = "address", length = 1000)
    private String address;

    @Column(name = "latitude", nullable = false, precision = 10, scale = 7)
    private BigDecimal latitude;

    @Column(name = "longitude", nullable = false, precision = 10, scale = 7)
    private BigDecimal longitude;

    @Column(name = "manager_name", length = 255)
    private String managerName;

    @Column(name = "manager_phone", length = 32)
    private String managerPhone;

    @Column(name = "manager_guardian_id")
    private UUID managerGuardianId;

    @Column(name = "recorded_at", nullable = false, updatable = false)
    private Instant recordedAt;

    protected LuggageStorageLocation() {
    }

    public LuggageStorageLocation(
            Luggage luggage,
            LuggageAssignment pickupAssignment,
            RegisteredStore registeredStore,
            LocationType locationType,
            String placeName,
            String address,
            BigDecimal latitude,
            BigDecimal longitude,
            String managerName,
            String managerPhone,
            UUID managerGuardianId,
            Instant recordedAt
    ) {
        this.luggage = Objects.requireNonNull(luggage, "luggage must not be null");
        this.pickupAssignment = Objects.requireNonNull(
                pickupAssignment, "pickupAssignment must not be null");
        this.registeredStore = registeredStore;
        this.locationType = Objects.requireNonNull(locationType, "locationType must not be null");
        this.placeName = normalizeOptional(placeName);
        this.address = normalizeOptional(address);
        this.latitude = Objects.requireNonNull(latitude, "latitude must not be null");
        this.longitude = Objects.requireNonNull(longitude, "longitude must not be null");
        this.managerName = normalizeOptional(managerName);
        this.managerPhone = normalizeOptional(managerPhone);
        this.managerGuardianId = managerGuardianId;
        this.recordedAt = Objects.requireNonNull(recordedAt, "recordedAt must not be null");
        if (locationType == LocationType.REGISTERED_STORE && registeredStore == null) {
            throw new IllegalArgumentException("A registered store location requires a store");
        }
        if (locationType != LocationType.REGISTERED_STORE && registeredStore != null) {
            throw new IllegalArgumentException("Only registered-store locations may reference a store");
        }
        if (locationType == LocationType.WITH_GUARDIAN && managerGuardianId == null) {
            throw new IllegalArgumentException("A Guardian location requires the responsible Guardian");
        }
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

    public Luggage getLuggage() {
        return luggage;
    }

    public LuggageAssignment getPickupAssignment() {
        return pickupAssignment;
    }

    public RegisteredStore getRegisteredStore() {
        return registeredStore;
    }

    public LocationType getLocationType() {
        return locationType;
    }

    public String getPlaceName() {
        return placeName;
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

    public UUID getManagerGuardianId() {
        return managerGuardianId;
    }

    public Instant getRecordedAt() {
        return recordedAt;
    }
}
