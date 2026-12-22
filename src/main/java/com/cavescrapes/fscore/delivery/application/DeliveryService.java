package com.cavescrapes.fscore.delivery.application;

import com.cavescrapes.fscore.delivery.api.dto.DeliveryCompletionRequest;
import com.cavescrapes.fscore.delivery.api.dto.DeliveryCompletionResponse;
import com.cavescrapes.fscore.guardian.application.GuardianService;
import com.cavescrapes.fscore.luggage.entity.Luggage;
import com.cavescrapes.fscore.luggage.entity.LuggageAssignment;
import com.cavescrapes.fscore.luggage.entity.LuggageAssignment.AssignmentStatus;
import com.cavescrapes.fscore.luggage.entity.LuggageAssignment.LegType;
import com.cavescrapes.fscore.luggage.repository.LuggageAssignmentRepository;
import com.cavescrapes.fscore.luggage.repository.LuggageRepository;
import com.cavescrapes.fscore.store.entity.LuggageStorageLocation;
import com.cavescrapes.fscore.store.entity.LuggageStorageLocation.LocationType;
import com.cavescrapes.fscore.store.repository.LuggageStorageLocationRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class DeliveryService {

    private static final List<AssignmentStatus> COMPLETED_PICKUP = List.of(AssignmentStatus.COMPLETED);

    private final LuggageRepository luggageRepository;
    private final LuggageAssignmentRepository luggageAssignmentRepository;
    private final LuggageStorageLocationRepository luggageStorageLocationRepository;
    private final GuardianService guardianService;
    private final Clock clock;

    public DeliveryService(
            LuggageRepository luggageRepository,
            LuggageAssignmentRepository luggageAssignmentRepository,
            LuggageStorageLocationRepository luggageStorageLocationRepository,
            GuardianService guardianService,
            Clock clock
    ) {
        this.luggageRepository = Objects.requireNonNull(luggageRepository, "luggageRepository must not be null");
        this.luggageAssignmentRepository = Objects.requireNonNull(
                luggageAssignmentRepository, "luggageAssignmentRepository must not be null");
        this.luggageStorageLocationRepository = Objects.requireNonNull(
                luggageStorageLocationRepository, "luggageStorageLocationRepository must not be null");
        this.guardianService = Objects.requireNonNull(guardianService, "guardianService must not be null");
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
    }

    @Transactional(readOnly = true)
    public void requestDeliveryOtp(UUID luggageId, UUID guardianId) {
        requireGuardianCustody(luggageId, guardianId, false);
        // TODO: Ask the Notification service to send a delivery OTP to the customer.
        throw new ResponseStatusException(
                HttpStatus.NOT_IMPLEMENTED, "Notification service integration is pending");
    }

    @Transactional
    public DeliveryCompletionResponse completeDelivery(
            UUID luggageId,
            UUID guardianId,
            DeliveryCompletionRequest request
    ) {
        Objects.requireNonNull(request, "request must not be null");
        request.validate();
        Luggage luggage = requireGuardianCustody(luggageId, guardianId, true);
        // TODO: Ask the Notification service to validate request.customerOtp() before completing delivery.

        Instant deliveredAt = Instant.now(clock);
        luggage.recordActualDeliveryTime(deliveredAt);
        return new DeliveryCompletionResponse(luggage.getId(), guardianId, deliveredAt);
    }

    private Luggage requireGuardianCustody(UUID luggageId, UUID guardianId, boolean lockForUpdate) {
        Objects.requireNonNull(guardianId, "guardianId must not be null");
        guardianService.requireApprovedGuardian(guardianId.toString());
        Luggage luggage = (lockForUpdate
                ? luggageRepository.findByIdForUpdate(luggageId)
                : luggageRepository.findById(luggageId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Luggage booking not found"));
        if (luggage.isCancelled()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Luggage booking is cancelled");
        }
        if (luggage.getActualDeliveryTime() != null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Luggage has already been delivered");
        }

        List<LuggageAssignment> completedPickups = luggageAssignmentRepository
                .findAllByLuggage_IdAndLegTypeAndStatusIn(luggageId, LegType.PICKUP, COMPLETED_PICKUP)
                .stream()
                .filter(assignment -> assignment.getActualPickupTime() != null)
                .toList();
        if (completedPickups.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Pickup has not been completed");
        }
        if (completedPickups.size() > 1) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Multiple completed pickup assignments exist");
        }
        if (!guardianId.equals(completedPickups.get(0).getGuardianId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Luggage is in another Guardian's custody");
        }

        LuggageStorageLocation lastLocation = luggageStorageLocationRepository
                .findFirstByLuggage_IdOrderByRecordedAtDesc(luggageId)
                .orElse(null);
        if (lastLocation != null && lastLocation.getLocationType() != LocationType.WITH_GUARDIAN) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Mark the store stop as retrieved before completing delivery");
        }
        return luggage;
    }
}
