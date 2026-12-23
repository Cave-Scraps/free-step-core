package com.cavescraps.fscore.store.repository;

import com.cavescraps.fscore.store.entity.LuggageStorageLocation;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LuggageStorageLocationRepository extends JpaRepository<LuggageStorageLocation, UUID> {

    Optional<LuggageStorageLocation> findFirstByLuggage_IdOrderByRecordedAtDesc(UUID luggageId);

    List<LuggageStorageLocation> findAllByLuggage_IdOrderByRecordedAtAsc(UUID luggageId);
}
