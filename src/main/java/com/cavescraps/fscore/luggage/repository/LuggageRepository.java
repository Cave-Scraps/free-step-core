package com.cavescraps.fscore.luggage.repository;

import jakarta.persistence.LockModeType;
import com.cavescraps.fscore.luggage.entity.Luggage;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LuggageRepository extends JpaRepository<Luggage, UUID> {

    Optional<Luggage> findByReferenceCode(String referenceCode);

    Page<Luggage> findByCustomerId(UUID customerId, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select luggage from Luggage luggage where luggage.id = :luggageId")
    Optional<Luggage> findByIdForUpdate(@Param("luggageId") UUID luggageId);
}
