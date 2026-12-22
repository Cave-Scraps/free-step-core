package com.cavescrapes.fscore.luggage.repository;

import com.cavescrapes.fscore.luggage.entity.PickupCompletion;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PickupCompletionRepository extends JpaRepository<PickupCompletion, UUID> {
}
