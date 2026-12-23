package com.cavescraps.fscore.guardian.earnings.repository;

import com.cavescraps.fscore.guardian.earnings.entity.GuardianEarning;
import com.cavescraps.fscore.guardian.earnings.entity.GuardianEarning.Status;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface GuardianEarningRepository extends JpaRepository<GuardianEarning, UUID> {

    List<GuardianEarning> findAllByGuardianIdOrderByRecordedAtDesc(UUID guardianId);

    Optional<GuardianEarning> findByLuggage_Id(UUID luggageId);

    long countByGuardianIdAndStatus(UUID guardianId, Status status);

    @Query("""
            select earning.currency as currency,
                   sum(earning.earningAmountMinor) as amountMinor
            from GuardianEarning earning
            where earning.guardianId = :guardianId
              and earning.status = com.cavescraps.fscore.guardian.earnings.entity.GuardianEarning.Status.ACCRUED
            group by earning.currency
            order by earning.currency
            """)
    List<CurrencyBalance> findAccruedBalances(UUID guardianId);

    interface CurrencyBalance {
        String getCurrency();

        Long getAmountMinor();
    }
}
