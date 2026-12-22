package com.cavescrapes.fscore.store.application;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.cavescrapes.fscore.guardian.application.GuardianService;
import com.cavescrapes.fscore.luggage.entity.Luggage;
import com.cavescrapes.fscore.luggage.entity.LuggageAssignment;
import com.cavescrapes.fscore.luggage.entity.LuggageAssignment.AssignmentStatus;
import com.cavescrapes.fscore.luggage.entity.LuggageAssignment.LegType;
import com.cavescrapes.fscore.luggage.repository.LuggageAssignmentRepository;
import com.cavescrapes.fscore.luggage.repository.LuggageRepository;
import com.cavescrapes.fscore.store.api.dto.CurrentLuggageLocationResponse;
import com.cavescrapes.fscore.store.api.dto.CurrentLuggageLocationResponse.GuardianPosition;
import com.cavescrapes.fscore.store.api.dto.CurrentLuggageLocationResponse.StoredPlace;
import com.cavescrapes.fscore.store.api.dto.CustomerTrackingResponse;
import com.cavescrapes.fscore.store.api.dto.CustomerTrackingResponse.LocationEvent;
import com.cavescrapes.fscore.store.api.dto.GuardianLocationUpdateRequest;
import com.cavescrapes.fscore.store.api.dto.StorageLocationRequest;
import com.cavescrapes.fscore.store.api.dto.StoreRegistrationRequest;
import com.cavescrapes.fscore.store.api.dto.StoreRegistrationSummary;
import com.cavescrapes.fscore.store.entity.LuggageStorageLocation;
import com.cavescrapes.fscore.store.entity.LuggageStorageLocation.LocationType;
import com.cavescrapes.fscore.store.entity.RegisteredStore;
import com.cavescrapes.fscore.store.entity.RegisteredStore.ApprovalStatus;
import com.cavescrapes.fscore.store.repository.LuggageStorageLocationRepository;
import com.cavescrapes.fscore.store.repository.RegisteredStoreRepository;

@Service
public class StoreService {

    private static final List<AssignmentStatus> COMPLETED_PICKUP = List.of(AssignmentStatus.COMPLETED);

    private final RegisteredStoreRepository registeredStoreRepository;
    private final LuggageStorageLocationRepository luggageStorageLocationRepository;
    private final LuggageRepository luggageRepository;
    private final LuggageAssignmentRepository luggageAssignmentRepository;
    private final GuardianService guardianService;
    private final Clock clock;

    public StoreService(
            RegisteredStoreRepository registeredStoreRepository,
            LuggageStorageLocationRepository luggageStorageLocationRepository,
            LuggageRepository luggageRepository,
            LuggageAssignmentRepository luggageAssignmentRepository,
            GuardianService guardianService,
            Clock clock
    ) {
        this.registeredStoreRepository = Objects.requireNonNull(
                registeredStoreRepository, "registeredStoreRepository must not be null");
        this.luggageStorageLocationRepository = Objects.requireNonNull(
                luggageStorageLocationRepository, "luggageStorageLocationRepository must not be null");
        this.luggageRepository = Objects.requireNonNull(luggageRepository, "luggageRepository must not be null");
        this.luggageAssignmentRepository = Objects.requireNonNull(
                luggageAssignmentRepository, "luggageAssignmentRepository must not be null");
        this.guardianService = Objects.requireNonNull(guardianService, "guardianService must not be null");
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
    }

    @Transactional
    public StoreRegistrationSummary registerStore(
            UUID submitterUserId,
            StoreRegistrationRequest request
    ) {
        Objects.requireNonNull(submitterUserId, "submitterUserId must not be null");
        Objects.requireNonNull(request, "request must not be null");
        request.validate();
        RegisteredStore store = registeredStoreRepository.save(new RegisteredStore(
                request.storeName(),
                request.address(),
                request.latitude(),
                request.longitude(),
                request.managerName(),
                request.managerPhone(),
                submitterUserId,
                Instant.now(clock)
        ));
        return toStoreRegistrationSummary(store);
    }

    @Transactional(readOnly = true)
    public List<StoreRegistrationSummary> myStoreRegistrations(UUID submitterUserId) {
        Objects.requireNonNull(submitterUserId, "submitterUserId must not be null");
        return registeredStoreRepository
                .findAllBySubmittedByUserIdOrderBySubmittedAtDesc(submitterUserId)
                .stream()
                .map(this::toStoreRegistrationSummary)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<StoreRegistrationSummary> approvedStores(UUID guardianId) {
        Objects.requireNonNull(guardianId, "guardianId must not be null");
        guardianService.requireApprovedGuardian(guardianId.toString());
        return registeredStoreRepository
                .findAllByApprovalStatusOrderByStoreNameAsc(ApprovalStatus.APPROVED)
                .stream()
                .map(this::toStoreRegistrationSummary)
                .toList();
    }

    @Transactional
    public CurrentLuggageLocationResponse markStoredLocation(
            UUID luggageId,
            UUID guardianId,
            StorageLocationRequest request
    ) {
        Objects.requireNonNull(request, "request must not be null");
        request.validate();
        CustodyContext context = requireCustody(luggageId, guardianId);
        LuggageStorageLocation previousLocation = luggageStorageLocationRepository
                .findFirstByLuggage_IdOrderByRecordedAtDesc(luggageId)
                .orElse(null);
        if (previousLocation != null && previousLocation.getLocationType() != LocationType.WITH_GUARDIAN) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Mark the current store stop as retrieved before recording another");
        }
        Instant recordedAt = nextLocationEventTime(previousLocation);
        LuggageStorageLocation location;

        if (request.registeredStoreId() != null) {
            RegisteredStore store = registeredStoreRepository.findById(request.registeredStoreId())
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Store not found"));
            if (store.getApprovalStatus() != ApprovalStatus.APPROVED) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Store is not approved for use");
            }
            location = new LuggageStorageLocation(
                    context.luggage(),
                    context.assignment(),
                    store,
                    LocationType.REGISTERED_STORE,
                    store.getStoreName(),
                    store.getAddress(),
                    store.getLatitude(),
                    store.getLongitude(),
                    store.getManagerName(),
                    store.getManagerPhone(),
                    null,
                    recordedAt
            );
        } else {
            UUID managerGuardianId = request.managerName() == null ? guardianId : null;
            location = new LuggageStorageLocation(
                    context.luggage(),
                    context.assignment(),
                    null,
                    LocationType.UNREGISTERED_STORE,
                    request.placeName(),
                    request.address(),
                    request.latitude(),
                    request.longitude(),
                    request.managerName(),
                    request.managerPhone(),
                    managerGuardianId,
                    recordedAt
            );
        }
        luggageStorageLocationRepository.save(location);
        return currentLuggageLocation(context.luggage(), context.assignment(), location);
    }

    @Transactional
    public CurrentLuggageLocationResponse recordGuardianLocation(
            UUID luggageId,
            UUID guardianId,
            GuardianLocationUpdateRequest request
    ) {
        Objects.requireNonNull(request, "request must not be null");
        request.validate();
        CustodyContext context = requireCustody(luggageId, guardianId);

        Instant updatedAt = Instant.now(clock);
        Map<String, Object> currentLocation = new LinkedHashMap<>();
        currentLocation.put("latitude", request.latitude());
        currentLocation.put("longitude", request.longitude());
        if (request.address() != null && !request.address().isBlank()) {
            currentLocation.put("address", request.address().trim());
        }
        if (request.accuracyMeters() != null) {
            currentLocation.put("accuracyMeters", request.accuracyMeters());
        }
        currentLocation.put("updatedAt", updatedAt.toString());
        context.assignment().setCurrentLocationRef(currentLocation);
        luggageAssignmentRepository.save(context.assignment());

        LuggageStorageLocation lastStoreLocation = luggageStorageLocationRepository
                .findFirstByLuggage_IdOrderByRecordedAtDesc(luggageId)
                .orElse(null);
        return currentLuggageLocation(context.luggage(), context.assignment(), lastStoreLocation);
    }

    @Transactional
    public CurrentLuggageLocationResponse markRetrievedFromStore(UUID luggageId, UUID guardianId) {
        CustodyContext context = requireCustody(luggageId, guardianId);
        LuggageStorageLocation currentLocation = luggageStorageLocationRepository
                .findFirstByLuggage_IdOrderByRecordedAtDesc(luggageId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.CONFLICT, "No stored location has been recorded"));
        if (currentLocation.getLocationType() == LocationType.WITH_GUARDIAN) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Luggage is already with the Guardian");
        }

        GuardianPosition position = readGuardianPosition(context.assignment().getCurrentLocationRef());
        if (position == null) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Guardian location must be updated before retrieving the luggage");
        }
        LuggageStorageLocation retrievedLocation = new LuggageStorageLocation(
                context.luggage(),
                context.assignment(),
                null,
                LocationType.WITH_GUARDIAN,
                null,
                position.address(),
                position.latitude(),
                position.longitude(),
                null,
                null,
                guardianId,
                nextLocationEventTime(currentLocation)
        );
        luggageStorageLocationRepository.save(retrievedLocation);
        return currentLuggageLocation(context.luggage(), context.assignment(), retrievedLocation);
    }

    @Transactional(readOnly = true)
    public CurrentLuggageLocationResponse guardianCurrentLocation(UUID luggageId, UUID guardianId) {
        CustodyContext context = requireCustody(luggageId, guardianId, false);
        LuggageStorageLocation lastStoreLocation = luggageStorageLocationRepository
                .findFirstByLuggage_IdOrderByRecordedAtDesc(luggageId)
                .orElse(null);
        return currentLuggageLocation(context.luggage(), context.assignment(), lastStoreLocation);
    }

    @Transactional(readOnly = true)
    public CustomerTrackingResponse customerTracking(UUID luggageId, UUID customerId) {
        Objects.requireNonNull(customerId, "customerId must not be null");
        Luggage luggage = luggageRepository.findById(luggageId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Luggage booking not found"));
        if (!customerId.equals(luggage.getCustomerId())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Luggage booking not found");
        }
        LuggageAssignment assignment = completedPickupAssignment(luggageId);
        LuggageStorageLocation lastStoreLocation = luggageStorageLocationRepository
                .findFirstByLuggage_IdOrderByRecordedAtDesc(luggageId)
                .orElse(null);
        CurrentLuggageLocationResponse currentLocation =
                currentLuggageLocation(luggage, assignment, lastStoreLocation);
        List<LocationEvent> locationHistory = luggageStorageLocationRepository
                .findAllByLuggage_IdOrderByRecordedAtAsc(luggageId)
                .stream()
                .map(this::toLocationEvent)
                .toList();
        return new CustomerTrackingResponse(
                currentLocation.luggageId(),
                luggage.getDropoffLocationRef(),
                currentLocation.currentLocationType(),
                currentLocation.storedPlace(),
                currentLocation.guardianPosition(),
                currentLocation.actualDeliveryTime(),
                locationHistory
        );
    }

    private CustodyContext requireCustody(UUID luggageId, UUID guardianId) {
        return requireCustody(luggageId, guardianId, true);
    }

    private CustodyContext requireCustody(UUID luggageId, UUID guardianId, boolean lockForUpdate) {
        Objects.requireNonNull(guardianId, "guardianId must not be null");
        guardianService.requireApprovedGuardian(guardianId.toString());
        Luggage luggage = (lockForUpdate
                ? luggageRepository.findByIdForUpdate(luggageId)
                : luggageRepository.findById(luggageId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Luggage booking not found"));
        if (luggage.isCancelled() || luggage.getActualDeliveryTime() != null) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Luggage is not currently in Guardian custody");
        }
        LuggageAssignment assignment = completedPickupAssignment(luggageId);
        if (!guardianId.equals(assignment.getGuardianId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Pickup is assigned to another Guardian");
        }
        return new CustodyContext(luggage, assignment);
    }

    private LuggageAssignment completedPickupAssignment(UUID luggageId) {
        List<LuggageAssignment> assignments = luggageAssignmentRepository
                .findAllByLuggage_IdAndLegTypeAndStatusIn(
                        luggageId, LegType.PICKUP, COMPLETED_PICKUP)
                .stream()
                .filter(assignment -> assignment.getActualPickupTime() != null)
                .toList();
        if (assignments.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Pickup has not been completed");
        }
        if (assignments.size() > 1) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Multiple completed pickup assignments exist");
        }
        return assignments.get(0);
    }

    private CurrentLuggageLocationResponse currentLuggageLocation(
            Luggage luggage,
            LuggageAssignment assignment,
            LuggageStorageLocation location
    ) {
        LocationType locationType = location == null
                ? LocationType.WITH_GUARDIAN
                : location.getLocationType();
        StoredPlace storedPlace = location == null || locationType == LocationType.WITH_GUARDIAN
                ? null
                : new StoredPlace(
                        location.getRegisteredStore() == null ? null : location.getRegisteredStore().getId(),
                        location.getPlaceName(),
                        location.getAddress(),
                        location.getLatitude(),
                        location.getLongitude(),
                        location.getManagerName(),
                        location.getManagerPhone(),
                        location.getManagerGuardianId(),
                        location.getRecordedAt()
                );
        GuardianPosition guardianPosition = luggage.getActualDeliveryTime() == null
                ? readGuardianPosition(assignment.getCurrentLocationRef())
                : null;
        return new CurrentLuggageLocationResponse(
                luggage.getId(),
                locationType,
                storedPlace,
                guardianPosition,
                luggage.getActualDeliveryTime()
        );
    }

    private GuardianPosition readGuardianPosition(Map<String, Object> currentLocation) {
        if (currentLocation == null) {
            return null;
        }
        BigDecimal latitude = asBigDecimal(currentLocation.get("latitude"));
        BigDecimal longitude = asBigDecimal(currentLocation.get("longitude"));
        if (latitude == null || longitude == null) {
            return null;
        }
        BigDecimal accuracyMeters = asBigDecimal(currentLocation.get("accuracyMeters"));
        String address = asOptionalString(currentLocation.get("address"));
        Instant updatedAt = null;
        Object updatedAtValue = currentLocation.get("updatedAt");
        if (updatedAtValue instanceof String value) {
            try {
                updatedAt = Instant.parse(value);
            } catch (DateTimeParseException ex) {
                throw new ResponseStatusException(
                        HttpStatus.INTERNAL_SERVER_ERROR, "Stored Guardian location timestamp is invalid", ex);
            }
        } else if (updatedAtValue != null) {
            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR, "Stored Guardian location timestamp is invalid");
        }
        return new GuardianPosition(latitude, longitude, address, accuracyMeters, updatedAt);
    }

    private String asOptionalString(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof String string) {
            return string;
        }
        throw new ResponseStatusException(
                HttpStatus.INTERNAL_SERVER_ERROR, "Stored Guardian location address is invalid");
    }

    private BigDecimal asBigDecimal(Object value) {
        if (value instanceof BigDecimal decimal) {
            return decimal;
        }
        if (value instanceof Number number) {
            try {
                return new BigDecimal(number.toString());
            } catch (NumberFormatException ex) {
                throw new ResponseStatusException(
                        HttpStatus.INTERNAL_SERVER_ERROR, "Stored Guardian location coordinate is invalid", ex);
            }
        }
        if (value instanceof String string) {
            try {
                return new BigDecimal(string);
            } catch (NumberFormatException ex) {
                throw new ResponseStatusException(
                        HttpStatus.INTERNAL_SERVER_ERROR, "Stored Guardian location coordinate is invalid", ex);
            }
        }
        if (value == null) {
            return null;
        }
        throw new ResponseStatusException(
                HttpStatus.INTERNAL_SERVER_ERROR, "Stored Guardian location coordinate is invalid");
    }

    private StoreRegistrationSummary toStoreRegistrationSummary(RegisteredStore store) {
        return new StoreRegistrationSummary(
                store.getId(),
                store.getStoreName(),
                store.getAddress(),
                store.getLatitude(),
                store.getLongitude(),
                store.getManagerName(),
                store.getManagerPhone(),
                store.getApprovalStatus(),
                store.getSubmittedAt()
        );
    }

    private LocationEvent toLocationEvent(LuggageStorageLocation location) {
        return new LocationEvent(
                location.getId(),
                location.getLocationType(),
                location.getRegisteredStore() == null ? null : location.getRegisteredStore().getId(),
                location.getPlaceName(),
                location.getAddress(),
                location.getLatitude(),
                location.getLongitude(),
                location.getManagerName(),
                location.getManagerPhone(),
                location.getManagerGuardianId(),
                location.getRecordedAt()
        );
    }

    private Instant nextLocationEventTime(LuggageStorageLocation previousLocation) {
        Instant eventTime = Instant.now(clock);
        if (previousLocation != null) {
            Instant nextAvailableTime = previousLocation.getRecordedAt().plusNanos(1_000);
            if (eventTime.isBefore(nextAvailableTime)) {
                eventTime = nextAvailableTime;
            }
        }
        return eventTime;
    }

    private record CustodyContext(Luggage luggage, LuggageAssignment assignment) {
    }
}
