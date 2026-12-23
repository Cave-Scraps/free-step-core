package com.cavescraps.fscore.luggage.repository;

import jakarta.persistence.LockModeType;
import com.cavescraps.fscore.luggage.entity.Luggage;
import java.time.Instant;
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

    @Query(
            value = """
                    select luggage
                    from Luggage luggage
                    where luggage.customerId = :customerId
                      and (
                          coalesce(:status, '') = ''
                          or (coalesce(:status, '') = 'ACTIVE'
                              and luggage.cancelledAt is null
                              and luggage.actualDeliveryTime is null)
                          or (coalesce(:status, '') = 'DELIVERED' and luggage.actualDeliveryTime is not null)
                          or (coalesce(:status, '') = 'CANCELLED' and luggage.cancelledAt is not null)
                      )
                      and luggage.createdAt >= coalesce(:from, luggage.createdAt)
                      and luggage.createdAt <= coalesce(:to, luggage.createdAt)
                      and lower(luggage.referenceCode)
                          like concat('%', lower(coalesce(:search, '')), '%')
                    """,
            countQuery = """
                    select count(luggage)
                    from Luggage luggage
                    where luggage.customerId = :customerId
                      and (
                          coalesce(:status, '') = ''
                          or (coalesce(:status, '') = 'ACTIVE'
                              and luggage.cancelledAt is null
                              and luggage.actualDeliveryTime is null)
                          or (coalesce(:status, '') = 'DELIVERED' and luggage.actualDeliveryTime is not null)
                          or (coalesce(:status, '') = 'CANCELLED' and luggage.cancelledAt is not null)
                      )
                      and luggage.createdAt >= coalesce(:from, luggage.createdAt)
                      and luggage.createdAt <= coalesce(:to, luggage.createdAt)
                      and lower(luggage.referenceCode)
                          like concat('%', lower(coalesce(:search, '')), '%')
                    """
    )
    Page<Luggage> findBookingHistory(
            @Param("customerId") UUID customerId,
            @Param("status") String status,
            @Param("from") Instant from,
            @Param("to") Instant to,
            @Param("search") String search,
            Pageable pageable
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select luggage from Luggage luggage where luggage.id = :luggageId")
    Optional<Luggage> findByIdForUpdate(@Param("luggageId") UUID luggageId);
}
