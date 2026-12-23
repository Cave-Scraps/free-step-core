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
import com.cavescraps.fscore.delivery.api.dto.DeliveryArrivalResponse;
import com.cavescraps.fscore.delivery.api.dto.DeliveryExceptionRequest;
import com.cavescraps.fscore.delivery.api.dto.DeliveryExceptionResponse;
import com.cavescraps.fscore.delivery.entity.DeliveryException;
import com.cavescraps.fscore.delivery.entity.DeliveryException.EscalationStatus;
import com.cavescraps.fscore.delivery.repository.DeliveryExceptionRepository;
import com.cavescraps.fscore.guardian.application.GuardianService;
import com.cavescraps.fscore.guardian.earnings.application.GuardianEarningsService;
import com.cavescraps.fscore.booking.application.CustomerLifecycleService;
import com.cavescraps.fscore.luggage.entity.CustomerAcknowledgment;
import com.cavescraps.fscore.luggage.entity.CustomerAcknowledgment.Stage;
import com.cavescraps.fscore.luggage.entity.CustomerAcknowledgment.Status;
import com.cavescraps.fscore.luggage.entity.LuggagePayment;
import com.cavescraps.fscore.luggage.entity.Luggage;
import com.cavescraps.fscore.luggage.entity.LuggageAssignment;
import com.cavescraps.fscore.luggage.entity.LuggageAssignment.AssignmentStatus;
import com.cavescraps.fscore.luggage.entity.LuggageAssignment.LegType;
import com.cavescraps.fscore.luggage.repository.LuggageAssignmentRepository;
import com.cavescraps.fscore.luggage.repository.CustomerAcknowledgmentRepository;
import com.cavescraps.fscore.luggage.repository.LuggagePaymentRepository;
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
            AssignmentStatus.IN_PROGRESS,
            AssignmentStatus.AWAITING_CUSTOMER_ACKNOWLEDGMENT,
            AssignmentStatus.CUSTOMER_ACKNOWLEDGED,
            AssignmentStatus.CUSTOMER_ACKNOWLEDGMENT_REJECTED
    );

    private final LuggageRepository luggageRepository;
    private final LuggageAssignmentRepository luggageAssignmentRepository;
    private final LuggageStorageLocationRepository luggageStorageLocationRepository;
    private final DeliveryExceptionRepository deliveryExceptionRepository;
    private final GuardianService guardianService;
    private final GuardianEarningsService guardianEarningsService;
    private final CustomerLifecycleService customerLifecycleService;
    private final CustomerAcknowledgmentRepository acknowledgmentRepository;
    private final LuggagePaymentRepository paymentRepository;
    private final Clock clock;

    public DeliveryService(
            LuggageRepository luggageRepository,
            LuggageAssignmentRepository luggageAssignmentRepository,
            LuggageStorageLocationRepository luggageStorageLocationRepository,
            DeliveryExceptionRepository deliveryExceptionRepository,
            GuardianService guardianService,
            GuardianEarningsService guardianEarningsService,
            CustomerLifecycleService customerLifecycleService,
            CustomerAcknowledgmentRepository acknowledgmentRepository,
            LuggagePaymentRepository paymentRepository,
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
        this.customerLifecycleService = Objects.requireNonNull(customerLifecycleService);
        this.acknowledgmentRepository = Objects.requireNonNull(acknowledgmentRepository);
        this.paymentRepository = Objects.requireNonNull(paymentRepository);
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
    }

    @Transactional
    public DeliveryArrivalResponse arriveAtDrop(UUID luggageId, UUID guardianId) {
        CustodyContext context = requireGuardianCustody(luggageId, guardianId, true);
        Instant arrivedAt = Instant.now(clock);
        LuggageAssignment assignment = context.deliveryAssignment();
        if (assignment == null) {
            assignment = createDeliveryAssignment(
                    context, guardianId, context.luggage().getDropoffLocationRef(), arrivedAt);
        }
        if (assignment.getStatus() != AssignmentStatus.AWAITING_CUSTOMER_ACKNOWLEDGMENT) {
            try {
                assignment.awaitCustomerAcknowledgment();
            } catch (IllegalStateException ex) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, ex.getMessage(), ex);
            }
        }
        CustomerAcknowledgment acknowledgment =
                customerLifecycleService.createDeliveryAcknowledgment(context.luggage(), assignment);
        return new DeliveryArrivalResponse(
                luggageId,
                assignment.getId(),
                acknowledgment.getQuoteVersion(),
                acknowledgment.getQuotedAmountMinor(),
                acknowledgment.getCurrency()
        );
    }

    @Transactional(readOnly = true)
    public void requestDeliveryOtp(UUID luggageId, UUID guardianId) {
        CustodyContext context = requireGuardianCustody(luggageId, guardianId, false);
        requireDeliveryGate(context);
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
        LuggageAssignment deliveryAssignment = requireDeliveryGate(context);
        validateDeliveryOtp(request.customerOtp(), luggageId, guardianId);

        Instant deliveredAt = Instant.now(clock);
        deliveryAssignment.setDeliveryDropoffLocationRef(context.luggage().getDropoffLocationRef());
        deliveryAssignment.completeDelivery(deliveredAt);
        context.luggage().recordActualDeliveryTime(deliveredAt);
        guardianEarningsService.recordDeliveryCompletion(context.luggage(), deliveryAssignment);
        return new DeliveryCompletionResponse(context.luggage().getId(), guardianId, deliveredAt);
    }

    private void validateDeliveryOtp(String customerOtp, UUID luggageId, UUID guardianId) {
        // Fail closed until Notification provides OTP verification.
        throw new ResponseStatusException(HttpStatus.NOT_IMPLEMENTED, "Notification OTP validation is pending");
    }

    private LuggageAssignment requireDeliveryGate(CustodyContext context) {
        LuggageAssignment assignment = context.deliveryAssignment();
        if (assignment == null || assignment.getStatus() != AssignmentStatus.CUSTOMER_ACKNOWLEDGED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Customer delivery acknowledgment is required");
        }
        LuggagePayment payment = paymentRepository.findByLuggage_Id(context.luggage().getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "Pricing quote is unavailable"));
        CustomerAcknowledgment deliveryAcknowledgment = acknowledgmentRepository
                .findFirstByAssignment_IdAndStageOrderByQuoteVersionDesc(assignment.getId(), Stage.DELIVERY)
                .filter(row -> row.getStatus() == Status.ACCEPTED)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.CONFLICT, "Customer delivery acknowledgment is required"));
        if (deliveryAcknowledgment.getQuoteVersion() != payment.getPricingVersion()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The acknowledged quote is no longer current");
        }
        CustomerAcknowledgment pickupAcknowledgment = acknowledgmentRepository
                .findFirstByAssignment_IdAndStageOrderByQuoteVersionDesc(
                        context.pickupAssignment().getId(), Stage.PICKUP)
                .filter(row -> row.getStatus() == Status.ACCEPTED)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.CONFLICT, "Accepted pickup acknowledgment is required"));
        if (pickupAcknowledgment.getPaymentTiming() == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Customer payment timing is missing");
        }
        if (payment.getPaymentStatus() != LuggagePayment.PaymentStatus.CAPTURED
                && payment.getPaymentStatus() != LuggagePayment.PaymentStatus.NOT_REQUIRED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Payment must be verified before delivery");
        }
        return assignment;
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
