package com.cavescraps.fscore.pickup.application;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.time.Instant;

import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.cavescraps.fscore.booking.api.dto.PickupCompletionRequest;
import com.cavescraps.fscore.booking.api.dto.PickupCompletionResponse;
import com.cavescraps.fscore.booking.api.dto.PickupCompletionResponse.InventoryStatus;
import com.cavescraps.fscore.booking.api.dto.PickupCompletionResponse.PieceComparison;
import com.cavescraps.fscore.booking.api.dto.PickupCompletionResponse.PricingUpdate;
import com.cavescraps.fscore.common.api.dto.PageResponse;
import com.cavescraps.fscore.common.application.HistoryQuerySupport;
import com.cavescraps.fscore.customer.CustomerService;
import com.cavescraps.fscore.guardian.application.GuardianService;
import com.cavescraps.fscore.luggage.entity.Luggage;
import com.cavescraps.fscore.luggage.entity.LuggageAssignment;
import com.cavescraps.fscore.luggage.entity.LuggageAssignment.AssignmentStatus;
import com.cavescraps.fscore.luggage.entity.LuggageAssignment.LegType;
import com.cavescraps.fscore.luggage.entity.LuggagePiece;
import com.cavescraps.fscore.luggage.entity.PickupCompletion;
import com.cavescraps.fscore.luggage.entity.PickupVerifiedPiece;
import com.cavescraps.fscore.luggage.repository.LuggageAssignmentRepository;
import com.cavescraps.fscore.luggage.repository.LuggagePieceRepository;
import com.cavescraps.fscore.luggage.repository.LuggageRepository;
import com.cavescraps.fscore.luggage.repository.PickupCompletionRepository;
import com.cavescraps.fscore.pickup.api.dto.GuardianPickupDetails;
import com.cavescraps.fscore.pickup.api.dto.GuardianPickupDetails.BookedPiece;
import com.cavescraps.fscore.pickup.api.dto.GuardianPickupHistoryItem;
import com.cavescraps.fscore.pickup.api.dto.GuardianPickupSummary;
import com.cavescraps.fscore.pickup.api.dto.PickupExceptionRequest;
import com.cavescraps.fscore.pickup.api.dto.PickupExceptionResponse;

@Service
public class PickupService {

    private static final List<AssignmentStatus> ACTIVE_PICKUP_STATUSES = List.of(
            AssignmentStatus.ASSIGNED,
            AssignmentStatus.ACCEPTED,
            AssignmentStatus.IN_PROGRESS
    );

    private final LuggageRepository luggageRepository;
    private final LuggagePieceRepository luggagePieceRepository;
    private final LuggageAssignmentRepository luggageAssignmentRepository;
    private final PickupCompletionRepository pickupCompletionRepository;
    private final CustomerService customerService;
    private final GuardianService guardianService;
    private final Clock clock;

    public PickupService(
            LuggageRepository luggageRepository,
            LuggagePieceRepository luggagePieceRepository,
            LuggageAssignmentRepository luggageAssignmentRepository,
            PickupCompletionRepository pickupCompletionRepository,
            CustomerService customerService,
            GuardianService guardianService,
            Clock clock
    ) {
        this.luggageRepository = Objects.requireNonNull(luggageRepository, "luggageRepository must not be null");
        this.luggagePieceRepository = Objects.requireNonNull(
                luggagePieceRepository, "luggagePieceRepository must not be null");
        this.luggageAssignmentRepository = Objects.requireNonNull(
                luggageAssignmentRepository, "luggageAssignmentRepository must not be null");
        this.pickupCompletionRepository = Objects.requireNonNull(
                pickupCompletionRepository, "pickupCompletionRepository must not be null");
        this.customerService = Objects.requireNonNull(customerService, "customerService must not be null");
        this.guardianService = Objects.requireNonNull(guardianService, "guardianService must not be null");
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
    }

    @Transactional(readOnly = true)
    public List<GuardianPickupSummary> assignedPickups(UUID guardianId) {
        Objects.requireNonNull(guardianId, "guardianId must not be null");
        guardianService.requireApprovedGuardian(guardianId.toString());
        return luggageAssignmentRepository
                .findAllByGuardianIdAndLegTypeAndStatusInOrderByAssignedAtDesc(
                        guardianId, LegType.PICKUP, ACTIVE_PICKUP_STATUSES)
                .stream()
                .map(this::toGuardianPickupSummary)
                .toList();
    }

    @Transactional(readOnly = true)
    public PageResponse<GuardianPickupHistoryItem> pickupHistory(
            UUID guardianId,
            AssignmentStatus status,
            Instant from,
            Instant to,
            String search,
            int page,
            int size
    ) {
        Objects.requireNonNull(guardianId, "guardianId must not be null");
        guardianService.requireApprovedGuardian(guardianId.toString());
        HistoryQuerySupport.validateDateRange(from, to);
        String normalizedSearch = HistoryQuerySupport.normalizeSearch(search, 255);
        Page<LuggageAssignment> assignments = luggageAssignmentRepository.findPickupHistory(
                guardianId,
                LegType.PICKUP,
                status,
                from,
                to,
                normalizedSearch,
                HistoryQuerySupport.pageable(page, size, "assignedAt")
        );
        return PageResponse.from(assignments.map(this::toPickupHistoryItem));
    }

    @Transactional(readOnly = true)
    public void requestPickupOtp(UUID luggageId, UUID guardianId) {
        Objects.requireNonNull(guardianId, "guardianId must not be null");
        guardianService.requireApprovedGuardian(guardianId.toString());
        Luggage luggage = luggageRepository.findById(luggageId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Luggage booking not found"));
        if (luggage.isCancelled()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Luggage booking is cancelled");
        }
        List<LuggageAssignment> guardianAssignments = activePickupAssignments(luggageId).stream()
                .filter(assignment -> guardianId.equals(assignment.getGuardianId()))
                .toList();
        if (guardianAssignments.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Assigned pickup booking not found");
        }
        if (guardianAssignments.size() > 1) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Multiple active pickup assignments exist");
        }
        AssignmentStatus status = guardianAssignments.get(0).getStatus();
        if (status != AssignmentStatus.ACCEPTED && status != AssignmentStatus.IN_PROGRESS) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Guardian must accept the pickup before requesting its OTP");
        }

        // TODO: Ask the Notification service to send a pickup OTP to the customer.
        throw new ResponseStatusException(
                HttpStatus.NOT_IMPLEMENTED, "Notification service integration is pending");
    }

    @Transactional(readOnly = true)
    public GuardianPickupDetails pickupDetails(UUID luggageId, UUID guardianId) {
        Objects.requireNonNull(guardianId, "guardianId must not be null");
        guardianService.requireApprovedGuardian(guardianId.toString());

        Luggage luggage = luggageRepository.findById(luggageId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Luggage booking not found"));
        List<LuggageAssignment> guardianAssignments = activePickupAssignments(luggageId).stream()
                .filter(candidate -> guardianId.equals(candidate.getGuardianId()))
                .toList();
        if (guardianAssignments.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Assigned pickup booking not found");
        }
        if (guardianAssignments.size() > 1) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Multiple active pickup assignments exist");
        }
        LuggageAssignment assignment = guardianAssignments.get(0);
        List<BookedPiece> pieces = luggagePieceRepository
                .findAllByLuggage_IdOrderByPieceNumberAsc(luggageId)
                .stream()
                .map(piece -> new BookedPiece(
                        piece.getId(),
                        piece.getPieceNumber(),
                        piece.getPieceType(),
                        piece.getServiceType(),
                        piece.getDescription(),
                        piece.getImageUrls(),
                        piece.getEstimatedWeightKg()
                ))
                .toList();
        CustomerService.CustomerContact customerContact = customerService.contact(luggage.getCustomerId());

        return new GuardianPickupDetails(
                luggage.getId(),
                luggage.getReferenceCode(),
                luggage.getCustomerId(),
                customerContact.displayName(),
                customerContact.phoneNumber(),
                luggage.getPickupLocationRef(),
                luggage.getScheduledPickupTime(),
                luggage.getEstimatedPickupTime(),
                assignment.getStatus(),
                assignment.getAssignedAt(),
                assignment.getAcceptedAt(),
                luggage.getPieceCount(),
                luggage.getEstimatedTotalKg(),
                pieces
        );
    }

    private GuardianPickupHistoryItem toPickupHistoryItem(LuggageAssignment assignment) {
        Luggage luggage = assignment.getLuggage();
        return new GuardianPickupHistoryItem(
                assignment.getId(),
                luggage.getId(),
                luggage.getReferenceCode(),
                luggage.getPickupLocationRef(),
                assignment.getStatus(),
                assignment.getAssignedAt(),
                assignment.getAcceptedAt(),
                assignment.getActualPickupTime(),
                assignment.getCompletedAt(),
                assignment.getCancelledAt(),
                luggage.getScheduledPickupTime(),
                luggage.getEstimatedPickupTime(),
                luggage.getPieceCount(),
                luggage.getEstimatedTotalKg()
        );
    }

    @Transactional
    public PickupExceptionResponse cancelPickup(
            UUID luggageId,
            UUID guardianId,
            PickupExceptionRequest request
    ) {
        Objects.requireNonNull(guardianId, "guardianId must not be null");
        Objects.requireNonNull(request, "request must not be null");
        request.validate();

        Luggage luggage = lockLuggage(luggageId);
        guardianService.requireApprovedGuardian(guardianId.toString());
        if (luggage.isCancelled()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Luggage booking is already cancelled");
        }
        ensurePickupNotCompleted(luggageId);

        List<LuggageAssignment> activeAssignments = activePickupAssignments(luggageId);
        if (activeAssignments.size() != 1) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    activeAssignments.isEmpty()
                            ? "No active pickup assignment exists"
                            : "Multiple active pickup assignments exist");
        }
        LuggageAssignment assignment = activeAssignments.get(0);
        if (!guardianId.equals(assignment.getGuardianId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Pickup is assigned to another Guardian");
        }
        if (assignment.getStatus() != AssignmentStatus.ACCEPTED
                && assignment.getStatus() != AssignmentStatus.IN_PROGRESS) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Guardian must accept the pickup before reporting an exception");
        }

        Instant cancelledAt = Instant.now(clock);
        luggage.cancel(request.reasonCode(), request.reason(), cancelledAt);
        assignment.cancelPickup(cancelledAt);

        // TODO: Notify the customer and dispatch after the cancellation commits.
        return new PickupExceptionResponse(
                luggage.getId(),
                assignment.getId(),
                luggage.isCancelled(),
                assignment.getStatus(),
                luggage.getCancellationReasonCode(),
                luggage.getCancellationReason(),
                luggage.getCancelledAt()
        );
    }

    @Transactional
    public PickupCompletionResponse completePickup(
            UUID luggageId,
            UUID guardianId,
            PickupCompletionRequest request
    ) {
        Objects.requireNonNull(guardianId, "guardianId must not be null");
        Objects.requireNonNull(request, "request must not be null");
        request.validate();
        // TODO: Ask the Notification service to validate request.customerOtp() before completing pickup.

        Luggage luggage = lockLuggage(luggageId);
        guardianService.requireApprovedGuardian(guardianId.toString());
        if (luggage.isCancelled()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Luggage booking is cancelled");
        }
        ensurePickupNotCompleted(luggageId);

        List<LuggageAssignment> activeAssignments = activePickupAssignments(luggageId);
        if (activeAssignments.size() != 1) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    activeAssignments.isEmpty()
                            ? "No active pickup assignment exists"
                            : "Multiple active pickup assignments exist");
        }
        LuggageAssignment assignment = activeAssignments.get(0);
        if (!guardianId.equals(assignment.getGuardianId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Pickup is assigned to another Guardian");
        }
        if (assignment.getStatus() != AssignmentStatus.ACCEPTED
                && assignment.getStatus() != AssignmentStatus.IN_PROGRESS) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Guardian must accept the pickup before completing it");
        }

        List<LuggagePiece> bookedPieces = luggagePieceRepository
                .findAllByLuggage_IdOrderByPieceNumberAsc(luggageId);
        Map<UUID, LuggagePiece> bookedPiecesById = new HashMap<>();
        for (LuggagePiece bookedPiece : bookedPieces) {
            bookedPiecesById.put(bookedPiece.getId(), bookedPiece);
        }

        Set<UUID> reconciledBookedPieceIds = new HashSet<>();
        for (PickupCompletionRequest.VerifiedPieceRequest verifiedPiece : request.pieces()) {
            UUID bookedPieceId = verifiedPiece.bookedPieceId();
            if (bookedPieceId != null) {
                requireBookedPiece(bookedPiecesById, bookedPieceId);
                reconciledBookedPieceIds.add(bookedPieceId);
            }
        }
        List<UUID> missingBookedPieceIds = request.missingBookedPieceIds() == null
                ? List.of()
                : request.missingBookedPieceIds();
        for (UUID missingBookedPieceId : missingBookedPieceIds) {
            requireBookedPiece(bookedPiecesById, missingBookedPieceId);
            reconciledBookedPieceIds.add(missingBookedPieceId);
        }
        if (reconciledBookedPieceIds.size() != bookedPieces.size()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Every booked piece must be matched to a collected piece or marked missing");
        }

        BigDecimal verifiedTotalKg = BigDecimal.ZERO;
        for (PickupCompletionRequest.VerifiedPieceRequest verifiedPiece : request.pieces()) {
            verifiedTotalKg = verifiedTotalKg.add(verifiedPiece.actualWeightKg());
        }
        if (verifiedTotalKg.precision() > 10) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "The verified total weight exceeds the supported range");
        }

        Instant completedAt = Instant.now(clock);
        PickupCompletion completion = new PickupCompletion(assignment, true, completedAt);
        int recordNumber = 0;
        int actualPieceNumber = 0;
        for (PickupCompletionRequest.VerifiedPieceRequest verifiedPiece : request.pieces()) {
            LuggagePiece bookedPiece = verifiedPiece.bookedPieceId() == null
                    ? null
                    : bookedPiecesById.get(verifiedPiece.bookedPieceId());
            BigDecimal actualWeightKg = verifiedPiece.actualWeightKg().setScale(3);
            if (bookedPiece != null) {
                bookedPiece.recordVerifiedWeight(actualWeightKg);
            }
            completion.addPiece(PickupVerifiedPiece.collected(
                    bookedPiece,
                    ++recordNumber,
                    ++actualPieceNumber,
                    verifiedPiece.pieceType(),
                    verifiedPiece.serviceType(),
                    verifiedPiece.description(),
                    actualWeightKg,
                    verifiedPiece.sealTagCode(),
                    verifiedPiece.photoRefs()
            ));
        }
        for (UUID missingBookedPieceId : missingBookedPieceIds) {
            completion.addPiece(PickupVerifiedPiece.notCollected(
                    bookedPiecesById.get(missingBookedPieceId), ++recordNumber));
        }

        luggage.recordPickupVerification(request.pieces().size(), verifiedTotalKg.setScale(3));
        assignment.completePickup(completedAt);
        pickupCompletionRepository.save(completion);

        // TODO: Replace the placeholder amount with the Pricing service result.
        PricingUpdate pricing = new PricingUpdate(0L);
        return toPickupCompletionResponse(
                luggage, assignment, completion, bookedPieces, pricing);
    }

    private Luggage lockLuggage(UUID luggageId) {
        Objects.requireNonNull(luggageId, "luggageId must not be null");
        return luggageRepository.findByIdForUpdate(luggageId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Luggage booking not found"));
    }

    private List<LuggageAssignment> activePickupAssignments(UUID luggageId) {
        return luggageAssignmentRepository.findAllByLuggage_IdAndLegTypeAndStatusIn(
                luggageId, LegType.PICKUP, ACTIVE_PICKUP_STATUSES);
    }

    private GuardianPickupSummary toGuardianPickupSummary(LuggageAssignment assignment) {
        Luggage luggage = assignment.getLuggage();
        return new GuardianPickupSummary(
                luggage.getId(),
                luggage.getReferenceCode(),
                luggage.getPickupLocationRef(),
                luggage.getScheduledPickupTime(),
                luggage.getEstimatedPickupTime(),
                assignment.getStatus(),
                assignment.getAssignedAt(),
                assignment.getAcceptedAt(),
                luggage.getPieceCount(),
                luggage.getEstimatedTotalKg()
        );
    }

    private LuggagePiece requireBookedPiece(Map<UUID, LuggagePiece> bookedPiecesById, UUID pieceId) {
        LuggagePiece bookedPiece = bookedPiecesById.get(pieceId);
        if (bookedPiece == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "A referenced booked piece does not belong to this booking");
        }
        return bookedPiece;
    }

    private PickupCompletionResponse toPickupCompletionResponse(
            Luggage luggage,
            LuggageAssignment assignment,
            PickupCompletion completion,
            List<LuggagePiece> bookedPieces,
            PricingUpdate pricing
    ) {
        Map<UUID, PickupVerifiedPiece> verifiedByBookedPieceId = new HashMap<>();
        List<PickupVerifiedPiece> additionalPieces = new ArrayList<>();
        for (PickupVerifiedPiece verifiedPiece : completion.getPieces()) {
            if (verifiedPiece.getBookedPiece() == null) {
                additionalPieces.add(verifiedPiece);
            } else {
                verifiedByBookedPieceId.put(verifiedPiece.getBookedPiece().getId(), verifiedPiece);
            }
        }

        List<PieceComparison> comparisons = new ArrayList<>();
        for (LuggagePiece bookedPiece : bookedPieces) {
            PickupVerifiedPiece verifiedPiece = verifiedByBookedPieceId.get(bookedPiece.getId());
            comparisons.add(toPieceComparison(bookedPiece, verifiedPiece));
        }
        for (PickupVerifiedPiece additionalPiece : additionalPieces) {
            comparisons.add(toPieceComparison(null, additionalPiece));
        }

        return new PickupCompletionResponse(
                luggage.getId(),
                assignment.getId(),
                assignment.getStatus(),
                assignment.getActualPickupTime(),
                completion.isCustomerAcknowledged(),
                luggage.getPieceCount(),
                luggage.getVerifiedPieceCount(),
                luggage.getVerifiedPieceCount() - luggage.getPieceCount(),
                luggage.getEstimatedTotalKg(),
                luggage.getVerifiedTotalKg(),
                luggage.getVerifiedTotalKg().subtract(luggage.getEstimatedTotalKg()),
                comparisons,
                pricing
        );
    }

    private PieceComparison toPieceComparison(
            LuggagePiece bookedPiece,
            PickupVerifiedPiece verifiedPiece
    ) {
        InventoryStatus status;
        if (verifiedPiece == null
                || verifiedPiece.getInventoryStatus() == PickupVerifiedPiece.InventoryStatus.NOT_COLLECTED) {
            status = InventoryStatus.NOT_COLLECTED;
        } else if (verifiedPiece.getInventoryStatus() == PickupVerifiedPiece.InventoryStatus.ADDITIONAL) {
            status = InventoryStatus.ADDITIONAL;
        } else {
            status = InventoryStatus.COLLECTED;
        }
        return new PieceComparison(
                bookedPiece == null ? null : bookedPiece.getId(),
                bookedPiece == null ? null : bookedPiece.getPieceNumber(),
                bookedPiece == null ? null : bookedPiece.getPieceType(),
                bookedPiece == null ? null : bookedPiece.getServiceType(),
                bookedPiece == null ? null : bookedPiece.getDescription(),
                bookedPiece == null ? null : bookedPiece.getEstimatedWeightKg(),
                verifiedPiece == null ? null : verifiedPiece.getActualPieceNumber(),
                verifiedPiece == null ? null : verifiedPiece.getPieceType(),
                verifiedPiece == null ? null : verifiedPiece.getServiceType(),
                verifiedPiece == null ? null : verifiedPiece.getDescription(),
                verifiedPiece == null ? null : verifiedPiece.getActualWeightKg(),
                bookedPiece == null || verifiedPiece == null
                        || verifiedPiece.getInventoryStatus() != PickupVerifiedPiece.InventoryStatus.COLLECTED
                        ? null
                        : verifiedPiece.getActualWeightKg().subtract(bookedPiece.getEstimatedWeightKg()),
                verifiedPiece == null ? null : verifiedPiece.getSealTagCode(),
                verifiedPiece == null ? List.of() : verifiedPiece.getPhotoRefs(),
                status
        );
    }

    private void ensurePickupNotCompleted(UUID luggageId) {
        if (luggageAssignmentRepository.existsByLuggage_IdAndLegTypeAndStatus(
                luggageId, LegType.PICKUP, AssignmentStatus.COMPLETED)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Pickup booking is already completed");
        }
    }

}
