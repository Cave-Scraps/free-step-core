package com.cavescraps.fscore.guardian.repository;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.cavescraps.fscore.guardian.entity.GuardianProfile;

public interface GuardianProfileRepository extends JpaRepository<GuardianProfile, UUID> {
}
