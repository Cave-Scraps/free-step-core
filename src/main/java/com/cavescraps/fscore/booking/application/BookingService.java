package com.cavescraps.fscore.booking.application;

import com.cavescraps.fscore.booking.api.dto.CreateBookingRequest;
import com.cavescraps.fscore.booking.api.dto.CreateBookingResponse;
import com.cavescraps.fscore.booking.api.dto.BookingAcceptedResponse;
import com.cavescraps.fscore.booking.api.dto.PickupAssignmentResponse;
import com.cavescraps.fscore.booking.api.dto.CustomerBookingHistoryItem;
import com.cavescraps.fscore.booking.api.dto.CustomerBookingHistoryItem.Status;
import com.cavescraps.fscore.common.api.dto.PageResponse;
import com.cavescraps.fscore.common.application.HistoryQuerySupport;
import com.cavescraps.fscore.guardian.application.GuardianService;
import com.cavescraps.fscore.luggage.entity.Luggage;
import com.cavescraps.fscore.luggage.entity.LuggageAssignment;
import com.cavescraps.fscore.luggage.entity.LuggageAssignment.AssignmentStatus;
import com.cavescraps.fscore.luggage.entity.LuggageAssignment.LegType;
import com.cavescraps.fscore.luggage.entity.LuggagePiece;
import com.cavescraps.fscore.luggage.repository.LuggageAssignmentRepository;
import com.cavescraps.fscore.luggage.repository.LuggagePieceRepository;
import com.cavescraps.fscore.luggage.repository.LuggageRepository;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import java.time.Instant;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class BookingService {

    private static final List<AssignmentStatus> ACTIVE_PICKUP_STATUSES = List.of(
            AssignmentStatus.ASSIGNED,
            AssignmentStatus.ACCEPTED,
            AssignmentStatus.IN_PROGRESS
    );

    private final LuggageRepository luggageRepository;
    private final LuggagePieceRepository luggagePieceRepository;
    private final LuggageAssignmentRepository luggageAssignmentRepository;
    private final GuardianService guardianService;
    private final Clock clock;

    public BookingService(
            LuggageRepository luggageRepository,
            LuggagePieceRepository luggagePieceRepository,
            LuggageAssignmentRepository luggageAssignmentRepository,
            GuardianService guardianService,
            Clock clock
    ) {
        this.luggageRepository = Objects.requireNonNull(luggageRepository, "luggageRepository must not be null");
        this.luggagePieceRepository = Objects.requireNonNull(
                luggagePieceRepository, "luggagePieceRepository must not be null");
        this.luggageAssignmentRepository = Objects.requireNonNull(
                luggageAssignmentRepository, "luggageAssignmentRepository must not be null");
        this.guardianService = Objects.requireNonNull(guardianService, "guardianService must not be null");
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
    }

    // TODO: Notify the assigned Guardian after the assignment commits.
    @Transactional
    public PickupAssignmentResponse assignPickup(UUID luggageId, UUID guardianId) {
        Objects.requireNonNull(guardianId, "guardianId must not be null");
        Luggage luggage = lockLuggage(luggageId);
        ensureBookingNotCancelled(luggage);
        guardianService.requireApprovedGuardian(guardianId.toString());

        List<LuggageAssignment> activeAssignments = activePickupAssignments(luggageId);
        if (activeAssignments.size() > 1) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Multiple active pickup assignments already exist");
        }
        if (!activeAssignments.isEmpty()) {
            LuggageAssignment existing = activeAssignments.get(0);
            if (guardianId.equals(existing.getGuardianId())) {
                return toPickupAssignmentResponse(existing);
            }
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Pickup booking is already assigned to another Guardian");
        }
        ensurePickupNotCompleted(luggageId);

        Instant now = Instant.now(clock);
        LuggageAssignment assignment = luggageAssignmentRepository.save(new LuggageAssignment(
                luggage,
                guardianId,
                LegType.PICKUP,
                AssignmentStatus.ASSIGNED,
                now,
                null,
                null,
                null
        ));
        return toPickupAssignmentResponse(assignment);
    }

    // TODO: Notify the booking customer after pickup acceptance commits.
    @Transactional
    public BookingAcceptedResponse acceptPickup(UUID luggageId, UUID guardianId) {
        Objects.requireNonNull(guardianId, "guardianId must not be null");
        Luggage luggage = lockLuggage(luggageId);
        ensureBookingNotCancelled(luggage);
        guardianService.requireApprovedGuardian(guardianId.toString());

        List<LuggageAssignment> activeAssignments = activePickupAssignments(luggageId);
        if (activeAssignments.size() > 1) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Multiple active pickup assignments already exist");
        }
        if (activeAssignments.isEmpty()) {
            ensurePickupNotCompleted(luggageId);
            Instant now = Instant.now(clock);
            LuggageAssignment assignment = luggageAssignmentRepository.save(new LuggageAssignment(
                    luggage,
                    guardianId,
                    LegType.PICKUP,
                    AssignmentStatus.ACCEPTED,
                    now,
                    now,
                    null,
                    null
            ));
            return toBookingAcceptedResponse(assignment);
        }

        LuggageAssignment assignment = activeAssignments.get(0);
        if (!guardianId.equals(assignment.getGuardianId())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Pickup booking is already assigned to another Guardian");
        }
        if (assignment.getStatus() == AssignmentStatus.ASSIGNED) {
            assignment.accept(Instant.now(clock));
            assignment = luggageAssignmentRepository.save(assignment);
        }
        return toBookingAcceptedResponse(assignment);
    }

    @Transactional
    public CreateBookingResponse createBooking(UUID customerId, CreateBookingRequest request) {
        Objects.requireNonNull(customerId, "customerId must not be null");
        Objects.requireNonNull(request, "request must not be null");
        request.validate();

        BigDecimal estimatedTotalKg = request.pieces().stream()
                .map(CreateBookingRequest.PieceRequest::estimatedWeightKg)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        // TODO: Ask Navigation to assess the requested schedule and calculate the estimated pickup time.
        Luggage luggage = luggageRepository.save(new Luggage(
                createReferenceCode(),
                customerId,
                request.pickupLocationRef().trim(),
                request.dropoffLocationRef().trim(),
                request.scheduledPickupTime(),
                null,
                request.scheduledDeliveryTime(),
                null,
                request.pieces().size(),
                estimatedTotalKg,
                null
        ));

        ArrayList<LuggagePiece> pieces = new ArrayList<>(request.pieces().size());
        for (int index = 0; index < request.pieces().size(); index++) {
            CreateBookingRequest.PieceRequest requestPiece = request.pieces().get(index);
            pieces.add(new LuggagePiece(
                    luggage,
                    index + 1,
                    requestPiece.pieceType(),
                    requestPiece.serviceType(),
                    null,
                    requestPiece.description(),
                    requestPiece.imageUrls(),
                    requestPiece.estimatedWeightKg(),
                    null
            ));
        }
        luggagePieceRepository.saveAll(pieces);

        // TODO: Notify eligible guardians after the booking is committed.
        return new CreateBookingResponse(
                luggage.getId(),
                luggage.getReferenceCode(),
                luggage.getScheduledPickupTime(),
                luggage.getEstimatedPickupTime(),
                luggage.getScheduledDeliveryTime(),
                luggage.getPieceCount(),
                luggage.getEstimatedTotalKg(),
                luggage.getCreatedAt()
        );
    }

    @Transactional(readOnly = true)
    public PageResponse<CustomerBookingHistoryItem> bookingHistory(
            UUID customerId,
            Status status,
            Instant from,
            Instant to,
            String search,
            int page,
            int size
    ) {
        Objects.requireNonNull(customerId, "customerId must not be null");
        HistoryQuerySupport.validateDateRange(from, to);
        String normalizedSearch = HistoryQuerySupport.normalizeSearch(search, 64);
        Page<Luggage> bookings = luggageRepository.findBookingHistory(
                customerId,
                status == null ? null : status.name(),
                from,
                to,
                normalizedSearch,
                HistoryQuerySupport.pageable(page, size, "createdAt")
        );
        return PageResponse.from(bookings.map(this::toBookingHistoryItem));
    }

    private CustomerBookingHistoryItem toBookingHistoryItem(Luggage luggage) {
        Status status = luggage.isCancelled()
                ? Status.CANCELLED
                : luggage.getActualDeliveryTime() == null ? Status.ACTIVE : Status.DELIVERED;
        return new CustomerBookingHistoryItem(
                luggage.getId(),
                luggage.getReferenceCode(),
                status,
                luggage.getPickupLocationRef(),
                luggage.getDropoffLocationRef(),
                luggage.getScheduledPickupTime(),
                luggage.getScheduledDeliveryTime(),
                luggage.getActualDeliveryTime(),
                luggage.getCreatedAt(),
                luggage.getPieceCount(),
                luggage.getEstimatedTotalKg()
        );
    }

    private String createReferenceCode() {
        return "FS-" + UUID.randomUUID()
                .toString()
                .replace("-", "")
                .substring(0, 16)
                .toUpperCase(Locale.ROOT);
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

    private void ensurePickupNotCompleted(UUID luggageId) {
        if (luggageAssignmentRepository.existsByLuggage_IdAndLegTypeAndStatus(
                luggageId, LegType.PICKUP, AssignmentStatus.COMPLETED)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Pickup booking is already completed");
        }
    }

    private void ensureBookingNotCancelled(Luggage luggage) {
        if (luggage.isCancelled()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Luggage booking is cancelled");
        }
    }

    private PickupAssignmentResponse toPickupAssignmentResponse(LuggageAssignment assignment) {
        return new PickupAssignmentResponse(
                assignment.getId(),
                assignment.getLuggage().getId(),
                assignment.getGuardianId(),
                assignment.getLegType(),
                assignment.getStatus(),
                assignment.getAssignedAt(),
                assignment.getAcceptedAt()
        );
    }

    private BookingAcceptedResponse toBookingAcceptedResponse(LuggageAssignment assignment) {
        return new BookingAcceptedResponse(
                assignment.getId(),
                assignment.getLuggage().getId(),
                assignment.getGuardianId(),
                assignment.getLegType(),
                assignment.getStatus(),
                assignment.getAssignedAt(),
                assignment.getAcceptedAt()
        );
    }
}
