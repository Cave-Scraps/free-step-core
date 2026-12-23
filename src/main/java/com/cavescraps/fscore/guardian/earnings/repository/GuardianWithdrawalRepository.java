package com.cavescraps.fscore.guardian.earnings.repository;

import com.cavescraps.fscore.guardian.earnings.entity.GuardianWithdrawal;
import com.cavescraps.fscore.guardian.earnings.entity.GuardianWithdrawal.Status;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface GuardianWithdrawalRepository extends JpaRepository<GuardianWithdrawal, UUID> {

    @Query(
            value = """
                    select withdrawal
                    from GuardianWithdrawal withdrawal
                    where withdrawal.guardianId = :guardianId
                      and withdrawal.status = coalesce(:status, withdrawal.status)
                      and withdrawal.currency = coalesce(:currency, withdrawal.currency)
                      and withdrawal.requestedAt >= coalesce(:from, withdrawal.requestedAt)
                      and withdrawal.requestedAt <= coalesce(:to, withdrawal.requestedAt)
                    """,
            countQuery = """
                    select count(withdrawal)
                    from GuardianWithdrawal withdrawal
                    where withdrawal.guardianId = :guardianId
                      and withdrawal.status = coalesce(:status, withdrawal.status)
                      and withdrawal.currency = coalesce(:currency, withdrawal.currency)
                      and withdrawal.requestedAt >= coalesce(:from, withdrawal.requestedAt)
                      and withdrawal.requestedAt <= coalesce(:to, withdrawal.requestedAt)
                    """
    )
    Page<GuardianWithdrawal> findHistory(
            @Param("guardianId") UUID guardianId,
            @Param("status") Status status,
            @Param("currency") String currency,
            @Param("from") Instant from,
            @Param("to") Instant to,
            Pageable pageable
    );

    @Query("""
            select coalesce(sum(withdrawal.amountMinor), 0)
            from GuardianWithdrawal withdrawal
            where withdrawal.guardianId = :guardianId
              and withdrawal.currency = :currency
              and withdrawal.status in :statuses
            """)
    long sumReservedAmount(
            @Param("guardianId") UUID guardianId,
            @Param("currency") String currency,
            @Param("statuses") List<Status> statuses
    );

    @Query("""
            select withdrawal.currency as currency,
                   sum(withdrawal.amountMinor) as amountMinor
            from GuardianWithdrawal withdrawal
            where withdrawal.guardianId = :guardianId
              and withdrawal.status in :statuses
            group by withdrawal.currency
            order by withdrawal.currency
            """)
    List<ReservedBalance> findReservedBalances(
            @Param("guardianId") UUID guardianId,
            @Param("statuses") List<Status> statuses
    );

    interface ReservedBalance {
        String getCurrency();

        Long getAmountMinor();
    }
}
