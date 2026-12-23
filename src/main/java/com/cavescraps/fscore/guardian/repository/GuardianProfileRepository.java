package com.cavescraps.fscore.guardian.repository;

import java.util.UUID;
import java.util.Optional;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.cavescraps.fscore.guardian.entity.GuardianProfile;

public interface GuardianProfileRepository extends JpaRepository<GuardianProfile, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select guardian from GuardianProfile guardian where guardian.guardianId = :guardianId")
    Optional<GuardianProfile> findByIdForUpdate(@Param("guardianId") UUID guardianId);
}
