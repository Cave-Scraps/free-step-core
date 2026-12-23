package com.cavescraps.fscore.delivery.application;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.cavescraps.fscore.delivery.api.dto.DeliveryCompletionRequest;
import com.cavescraps.fscore.delivery.api.dto.DeliveryCompletionResponse;
import com.cavescraps.fscore.delivery.api.dto.DeliveryExceptionRequest;
import com.cavescraps.fscore.delivery.api.dto.DeliveryExceptionResponse;
import com.cavescraps.fscore.delivery.entity.DeliveryException;
import com.cavescraps.fscore.delivery.entity.DeliveryException.EscalationStatus;
import com.cavescraps.fscore.delivery.repository.DeliveryExceptionRepository;
import com.cavescraps.fscore.guardian.application.GuardianService;
import com.cavescraps.fscore.guardian.earnings.application.GuardianEarningsService;
import com.cavescraps.fscore.luggage.entity.Luggage;
import com.cavescraps.fscore.luggage.entity.LuggageAssignment;
import com.cavescraps.fscore.luggage.entity.LuggageAssignment.AssignmentStatus;
import com.cavescraps.fscore.luggage.entity.LuggageAssignment.LegType;
import com.cavescraps.fscore.luggage.repository.LuggageAssignmentRepository;
import com.cavescraps.fscore.luggage.repository.LuggageRepository;
import com.cavescraps.fscore.store.entity.LuggageStorageLocation;
import com.cavescraps.fscore.store.entity.LuggageStorageLocation.LocationType;
import com.cavescraps.fscore.store.repository.LuggageStorageLocationRepository;

@Service
public class DeliveryService {

    private static final List<AssignmentStatus> COMPLETED_PICKUP = List.of(AssignmentStatus.COMPLETED);
    private static final List<AssignmentStatus> ACTIVE_DELIVERY = List.of(
            AssignmentStatus.ASSIGNED,
            AssignmentStatus.ACCEPTED,
            AssignmentStatus.IN_PROGRESS
    );

    private final LuggageRepository luggageRepository;
    private final LuggageAssignmentRepository luggageAssignmentRepository;
    private final LuggageStorageLocationRepository luggageStorageLocationRepository;
    private final DeliveryExceptionRepository deliveryExceptionRepository;
    private final GuardianService guardianService;
    private final GuardianEarningsService guardianEarningsService;
    private final Clock clock;

    public DeliveryService(
            LuggageRepository luggageRepository,
            LuggageAssignmentRepository luggageAssignmentRepository,
            LuggageStorageLocationRepository luggageStorageLocationRepository,
            DeliveryExceptionRepository deliveryExceptionRepository,
            GuardianService guardianService,
            GuardianEarningsService guardianEarningsService,
            Clock clock
    ) {
        this.luggageRepository = Objects.requireNonNull(luggageRepository, "luggageRepository must not be null");
        this.luggageAssignmentRepository = Objects.requireNonNull(
                luggageAssignmentRepository, "luggageAssignmentRepository must not be null");
        this.luggageStorageLocationRepository = Objects.requireNonNull(
                luggageStorageLocationRepository, "luggageStorageLocationRepository must not be null");
        this.deliveryExceptionRepository = Objects.requireNonNull(
                deliveryExceptionRepository, "deliveryExceptionRepository must not be null");
        this.guardianService = Objects.requireNonNull(guardianService, "guardianService must not be null");
        this.guardianEarningsService = Objects.requireNonNull(
                guardianEarningsService, "guardianEarningsService must not be null");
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
        CustodyContext context = requireGuardianCustody(luggageId, guardianId, true);
        // TODO: Ask the Notification service to validate request.customerOtp() before completing delivery.

        Instant deliveredAt = Instant.now(clock);
        LuggageAssignment deliveryAssignment = context.deliveryAssignment();
        if (deliveryAssignment == null) {
            deliveryAssignment = createDeliveryAssignment(
                    context, guardianId, context.luggage().getDropoffLocationRef(), deliveredAt);
        }
        deliveryAssignment.setDeliveryDropoffLocationRef(context.luggage().getDropoffLocationRef());
        deliveryAssignment.completeDelivery(deliveredAt);
        context.luggage().recordActualDeliveryTime(deliveredAt);
        guardianEarningsService.recordDeliveryCompletion(context.luggage(), deliveryAssignment);
        return new DeliveryCompletionResponse(context.luggage().getId(), guardianId, deliveredAt);
    }

    @Transactional
    public DeliveryExceptionResponse reportDeliveryException(
            UUID luggageId,
            UUID guardianId,
            DeliveryExceptionRequest request
    ) {
        Objects.requireNonNull(request, "request must not be null");
        request.validate();
        CustodyContext context = requireGuardianCustody(luggageId, guardianId, true);
        Luggage luggage = context.luggage();
        String previousDropoffLocationRef = luggage.getDropoffLocationRef();
        String newDropoffLocationRef = request.newDropoffLocationRef().trim();
        if (previousDropoffLocationRef.equals(newDropoffLocationRef)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "The replacement dropoff location must be different");
        }

        Instant reportedAt = Instant.now(clock);
        LuggageAssignment failedDeliveryAssignment = context.deliveryAssignment();
        if (failedDeliveryAssignment == null) {
            failedDeliveryAssignment = createDeliveryAssignment(
                    context, guardianId, previousDropoffLocationRef, reportedAt);
        }
        failedDeliveryAssignment.setDeliveryDropoffLocationRef(previousDropoffLocationRef);
        failedDeliveryAssignment.failDelivery(request.reasonCode(), request.reason(), reportedAt);
        LuggageAssignment replacementDeliveryAssignment = createDeliveryAssignment(
                context, guardianId, newDropoffLocationRef, reportedAt);
        failedDeliveryAssignment.linkReplacementDelivery(replacementDeliveryAssignment);
        luggage.updateDropoffLocationRef(newDropoffLocationRef);
        DeliveryException deliveryException = deliveryExceptionRepository.save(new DeliveryException(
                luggage,
                failedDeliveryAssignment,
                replacementDeliveryAssignment,
                guardianId,
                request.reasonCode(),
                request.reason(),
                previousDropoffLocationRef,
                newDropoffLocationRef,
                reportedAt
        ));

        // TODO: Escalate the replacement delivery to Dispatch for review.
        return new DeliveryExceptionResponse(
                deliveryException.getId(),
                luggage.getId(),
                failedDeliveryAssignment.getId(),
                replacementDeliveryAssignment.getId(),
                guardianId,
                deliveryException.getReasonCode(),
                deliveryException.getReason(),
                deliveryException.getPreviousDropoffLocationRef(),
                deliveryException.getNewDropoffLocationRef(),
                deliveryException.getEscalationStatus(),
                deliveryException.getReportedAt()
        );
    }

    @Transactional(readOnly = true)
    public List<DeliveryExceptionResponse> pendingDispatcherReview() {
        return deliveryExceptionRepository
                .findAllByEscalationStatusOrderByReportedAtAsc(EscalationStatus.PENDING_DISPATCH_REVIEW)
                .stream()
                .map(this::toDeliveryExceptionResponse)
                .toList();
    }

    private DeliveryExceptionResponse toDeliveryExceptionResponse(DeliveryException deliveryException) {
        return new DeliveryExceptionResponse(
                deliveryException.getId(),
                deliveryException.getLuggage().getId(),
                deliveryException.getFailedDeliveryAssignment().getId(),
                deliveryException.getReplacementDeliveryAssignment().getId(),
                deliveryException.getGuardianId(),
                deliveryException.getReasonCode(),
                deliveryException.getReason(),
                deliveryException.getPreviousDropoffLocationRef(),
                deliveryException.getNewDropoffLocationRef(),
                deliveryException.getEscalationStatus(),
                deliveryException.getReportedAt()
        );
    }

    private CustodyContext requireGuardianCustody(UUID luggageId, UUID guardianId, boolean lockForUpdate) {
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
        LuggageAssignment pickupAssignment = completedPickups.get(0);
        if (!guardianId.equals(pickupAssignment.getGuardianId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Luggage is in another Guardian's custody");
        }

        List<LuggageAssignment> activeDeliveryAssignments = luggageAssignmentRepository
                .findAllByLuggage_IdAndLegTypeAndStatusIn(luggageId, LegType.DELIVERY, ACTIVE_DELIVERY);
        if (activeDeliveryAssignments.size() > 1) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Multiple active delivery assignments exist");
        }
        LuggageAssignment activeDeliveryAssignment = activeDeliveryAssignments.isEmpty()
                ? null
                : activeDeliveryAssignments.get(0);
        if (activeDeliveryAssignment != null
                && !guardianId.equals(activeDeliveryAssignment.getGuardianId())) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN, "Delivery assignment belongs to another Guardian");
        }

        LuggageStorageLocation lastLocation = luggageStorageLocationRepository
                .findFirstByLuggage_IdOrderByRecordedAtDesc(luggageId)
                .orElse(null);
        if (lastLocation != null && lastLocation.getLocationType() != LocationType.WITH_GUARDIAN) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Mark the store stop as retrieved before completing delivery");
        }
        return new CustodyContext(luggage, pickupAssignment, activeDeliveryAssignment);
    }

    private LuggageAssignment createDeliveryAssignment(
            CustodyContext context,
            UUID guardianId,
            String dropoffLocationRef,
            Instant assignedAt
    ) {
        LuggageAssignment assignment = new LuggageAssignment(
                context.luggage(),
                guardianId,
                LegType.DELIVERY,
                AssignmentStatus.IN_PROGRESS,
                assignedAt,
                null,
                null,
                context.pickupAssignment().getCurrentLocationRef()
        );
        assignment.setDeliveryDropoffLocationRef(dropoffLocationRef);
        return luggageAssignmentRepository.save(assignment);
    }

    private record CustodyContext(
            Luggage luggage,
            LuggageAssignment pickupAssignment,
            LuggageAssignment deliveryAssignment
    ) {
    }
}
