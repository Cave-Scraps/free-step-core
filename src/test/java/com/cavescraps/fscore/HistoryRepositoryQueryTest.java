package com.cavescraps.fscore;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cavescraps.fscore.guardian.earnings.entity.GuardianWithdrawal.Status;
import com.cavescraps.fscore.guardian.earnings.repository.GuardianWithdrawalRepository;
import com.cavescraps.fscore.luggage.entity.LuggageAssignment.AssignmentStatus;
import com.cavescraps.fscore.luggage.entity.LuggageAssignment.LegType;
import com.cavescraps.fscore.luggage.repository.LuggageAssignmentRepository;
import com.cavescraps.fscore.luggage.repository.LuggageRepository;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

@SpringBootTest
class HistoryRepositoryQueryTest {

    @Autowired
    private GuardianWithdrawalRepository guardianWithdrawalRepository;

    @Autowired
    private LuggageAssignmentRepository luggageAssignmentRepository;

    @Autowired
    private LuggageRepository luggageRepository;

    @Test
    void executesFilteredPaginatedHistoryQueries() {
        UUID unknownUserId = UUID.randomUUID();

        assertTrue(guardianWithdrawalRepository.findHistory(
                unknownUserId,
                null,
                null,
                null,
                null,
                pageable("requestedAt")
        ).isEmpty());
        assertTrue(guardianWithdrawalRepository.findHistory(
                unknownUserId,
                Status.PENDING_ADMIN,
                "INR",
                null,
                null,
                pageable("requestedAt")
        ).isEmpty());
        assertTrue(luggageAssignmentRepository.findPickupHistory(
                unknownUserId,
                LegType.PICKUP,
                null,
                null,
                null,
                null,
                pageable("assignedAt")
        ).isEmpty());
        assertTrue(luggageAssignmentRepository.findPickupHistory(
                unknownUserId,
                LegType.PICKUP,
                AssignmentStatus.COMPLETED,
                null,
                null,
                "FS-",
                pageable("assignedAt")
        ).isEmpty());
        assertTrue(luggageRepository.findBookingHistory(
                unknownUserId,
                null,
                null,
                null,
                null,
                pageable("createdAt")
        ).isEmpty());
        assertTrue(luggageRepository.findBookingHistory(
                unknownUserId,
                "ACTIVE",
                null,
                null,
                "FS-",
                pageable("createdAt")
        ).isEmpty());
    }

    private Pageable pageable(String sortProperty) {
        return PageRequest.of(0, 20, Sort.by(Sort.Direction.DESC, sortProperty));
    }
}
