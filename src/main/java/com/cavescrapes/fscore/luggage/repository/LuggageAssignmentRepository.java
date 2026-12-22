package com.cavescrapes.fscore.luggage.repository;

import com.cavescrapes.fscore.luggage.entity.LuggageAssignment;
import com.cavescrapes.fscore.luggage.entity.LuggageAssignment.AssignmentStatus;
import com.cavescrapes.fscore.luggage.entity.LuggageAssignment.LegType;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LuggageAssignmentRepository extends JpaRepository<LuggageAssignment, UUID> {

    List<LuggageAssignment> findAllByLuggage_IdOrderByAssignedAtAsc(UUID luggageId);

    List<LuggageAssignment> findAllByGuardianIdOrderByAssignedAtDesc(UUID guardianId);

    List<LuggageAssignment> findAllByGuardianIdAndLegTypeAndStatusInOrderByAssignedAtDesc(
            UUID guardianId,
            LegType legType,
            Collection<AssignmentStatus> statuses
    );

    List<LuggageAssignment> findAllByLuggage_IdAndLegTypeAndStatusIn(
            UUID luggageId,
            LegType legType,
            Collection<AssignmentStatus> statuses
    );

    boolean existsByLuggage_IdAndLegTypeAndStatus(
            UUID luggageId,
            LegType legType,
            AssignmentStatus status
    );
}
