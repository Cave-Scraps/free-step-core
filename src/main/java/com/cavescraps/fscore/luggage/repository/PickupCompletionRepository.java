package com.cavescraps.fscore.luggage.repository;

import com.cavescraps.fscore.luggage.entity.PickupCompletion;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PickupCompletionRepository extends JpaRepository<PickupCompletion, UUID> {

    Optional<PickupCompletion> findByAssignment_Id(UUID assignmentId);
}
