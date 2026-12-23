package com.cavescraps.fscore.luggage.repository;

import com.cavescraps.fscore.luggage.entity.LuggageAssignment;
import com.cavescraps.fscore.luggage.entity.LuggageAssignment.AssignmentStatus;
import com.cavescraps.fscore.luggage.entity.LuggageAssignment.LegType;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import java.time.Instant;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LuggageAssignmentRepository extends JpaRepository<LuggageAssignment, UUID> {

    List<LuggageAssignment> findAllByLuggage_IdOrderByAssignedAtAsc(UUID luggageId);

    List<LuggageAssignment> findAllByGuardianIdOrderByAssignedAtDesc(UUID guardianId);

    List<LuggageAssignment> findAllByGuardianIdAndLegTypeAndStatusInOrderByAssignedAtDesc(
            UUID guardianId,
            LegType legType,
            Collection<AssignmentStatus> statuses
    );

    @EntityGraph(attributePaths = "luggage")
    @Query(
            value = """
                    select assignment
                    from LuggageAssignment assignment
                    join assignment.luggage luggage
                    where assignment.guardianId = :guardianId
                      and assignment.legType = :legType
                      and assignment.status = coalesce(:status, assignment.status)
                      and assignment.assignedAt >= coalesce(:from, assignment.assignedAt)
                      and assignment.assignedAt <= coalesce(:to, assignment.assignedAt)
                      and (
                          lower(luggage.referenceCode) like concat('%', lower(coalesce(:search, '')), '%')
                          or lower(luggage.pickupLocationRef)
                             like concat('%', lower(coalesce(:search, '')), '%')
                      )
                    """,
            countQuery = """
                    select count(assignment)
                    from LuggageAssignment assignment
                    join assignment.luggage luggage
                    where assignment.guardianId = :guardianId
                      and assignment.legType = :legType
                      and assignment.status = coalesce(:status, assignment.status)
                      and assignment.assignedAt >= coalesce(:from, assignment.assignedAt)
                      and assignment.assignedAt <= coalesce(:to, assignment.assignedAt)
                      and (
                          lower(luggage.referenceCode) like concat('%', lower(coalesce(:search, '')), '%')
                          or lower(luggage.pickupLocationRef)
                             like concat('%', lower(coalesce(:search, '')), '%')
                      )
                    """
    )
    Page<LuggageAssignment> findPickupHistory(
            @Param("guardianId") UUID guardianId,
            @Param("legType") LegType legType,
            @Param("status") AssignmentStatus status,
            @Param("from") Instant from,
            @Param("to") Instant to,
            @Param("search") String search,
            Pageable pageable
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
