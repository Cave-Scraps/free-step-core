package com.cavescraps.fscore.guardian.application;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.cavescraps.fscore.bff.BastionAuthClient;
import com.cavescraps.fscore.guardian.entity.GuardianProfile;
import com.cavescraps.fscore.guardian.entity.GuardianProfile.ApprovalStatus;
import com.cavescraps.fscore.guardian.repository.GuardianProfileRepository;

@Service
public class GuardianService {

    private final BastionAuthClient bastionAuthClient;
    private final GuardianProfileRepository guardianProfileRepository;
    private final Clock clock;

    public GuardianService(
            BastionAuthClient bastionAuthClient,
            GuardianProfileRepository guardianProfileRepository,
            Clock clock
    ) {
        this.bastionAuthClient = Objects.requireNonNull(
                bastionAuthClient, "bastionAuthClient must not be null");
        this.guardianProfileRepository = Objects.requireNonNull(
                guardianProfileRepository, "guardianProfileRepository must not be null");
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
    }

    @Transactional
    public GuardianRegistration register(String email, String password, String displayName) {
        if (email == null || email.isBlank() || password == null || password.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Email and password are required");
        }
        BastionAuthClient.RegistrationResponse registration = bastionAuthClient.registerUser(
                email.trim(), password, displayName);
        GuardianProfile saved = guardianProfileRepository.save(new GuardianProfile(registration.userId()));
        // TODO: Notify the Admin service after the pending Guardian profile commits.
        return new GuardianRegistration(saved.getGuardianId(), saved.getApprovalStatus(),
                registration.accessToken(), registration.refreshToken(), registration.expiresInSeconds());
    }

    public GuardianMe me(String accessToken) {
        BastionAuthClient.UserClaims claims = bastionAuthClient.currentUser(accessToken);
        GuardianProfile guardian = findGuardian(claims.subjectId());
        return new GuardianMe(
                claims.subjectId(),
                claims.tenantId(),
                claims.appId(),
                claims.roles(),
                guardian.getApprovalStatus(),
                guardian.getAverageRating(),
                guardian.getRatingCount()
        );
    }

    public void requireApprovedGuardian(String subjectId) {
        GuardianProfile guardian = findGuardian(subjectId);
        if (guardian.getApprovalStatus() != ApprovalStatus.APPROVED) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Guardian approval is required");
        }
    }

    public GuardianDetails profile(String accessToken) {
        BastionAuthClient.UserProfile userProfile = bastionAuthClient.profile(accessToken);
        GuardianProfile guardian = findGuardian(userProfile.subjectId());
        return new GuardianDetails(
                userProfile.subjectId(),
                userProfile.displayName(),
                userProfile.email(),
                userProfile.phoneNumber(),
                guardian.getApprovalStatus(),
                guardian.getAverageRating(),
                guardian.getRatingCount()
        );
    }

    public GuardianDetails updateProfile(String accessToken, String displayName, String phoneNumber) {
        if (displayName == null && phoneNumber == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "At least one profile field is required");
        }
        BastionAuthClient.UserClaims claims = bastionAuthClient.currentUser(accessToken);
        findGuardian(claims.subjectId());
        BastionAuthClient.UserProfile userProfile = bastionAuthClient.updateProfile(
                accessToken, displayName, phoneNumber);
        if (!claims.subjectId().equals(userProfile.subjectId())) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Bastion returned a different profile subject");
        }
        GuardianProfile guardian = findGuardian(userProfile.subjectId());
        return new GuardianDetails(
                userProfile.subjectId(),
                userProfile.displayName(),
                userProfile.email(),
                userProfile.phoneNumber(),
                guardian.getApprovalStatus(),
                guardian.getAverageRating(),
                guardian.getRatingCount()
        );
    }

    @Transactional
    public ApprovalResult decideApproval(
            UUID guardianId,
            ApprovalStatus decision,
            String reviewerAccessToken
    ) {
        BastionAuthClient.UserClaims reviewer = bastionAuthClient.currentUser(reviewerAccessToken);
        if (reviewer.roles().stream().noneMatch(role -> "ADMIN".equalsIgnoreCase(role))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Admin role is required");
        }
        UUID reviewerId = parseSubject(reviewer.subjectId(), "Invalid admin subject");
        GuardianProfile guardian = guardianProfileRepository.findById(guardianId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Guardian profile not found"));
        try {
            guardian.decideApproval(decision, reviewerId, Instant.now(clock));
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid approval decision", ex);
        } catch (IllegalStateException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Guardian profile was already reviewed", ex);
        }
        GuardianProfile saved = guardianProfileRepository.save(guardian);
        return new ApprovalResult(
                saved.getGuardianId(),
                saved.getApprovalStatus(),
                saved.getReviewedBy(),
                saved.getReviewedAt()
        );
    }

    private GuardianProfile findGuardian(String subjectId) {
        UUID guardianId = parseSubject(subjectId, "Invalid Guardian subject");
        return guardianProfileRepository.findById(guardianId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.FORBIDDEN, "Guardian profile is required"));
    }

    private UUID parseSubject(String subjectId, String message) {
        try {
            if (subjectId == null) {
                throw new IllegalArgumentException("subjectId must not be null");
            }
            return UUID.fromString(subjectId);
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, message, ex);
        }
    }

    public record GuardianRegistration(
            UUID subjectId,
            ApprovalStatus approvalStatus,
            String accessToken,
            String refreshToken,
            long expiresInSeconds
    ) {
    }

    public record GuardianDetails(
            String subjectId,
            String displayName,
            String email,
            String phoneNumber,
            ApprovalStatus approvalStatus,
            java.math.BigDecimal averageRating,
            long ratingCount
    ) {
    }

    public record GuardianMe(
        String subjectId,
        String tenantId,
        String appId,
        List<String> roles,
        ApprovalStatus approvalStatus,
        java.math.BigDecimal averageRating,
        long ratingCount
    ) {
    public GuardianMe {
        roles = List.copyOf(roles);
    }
    }

    public record ApprovalResult(
            UUID guardianId,
            ApprovalStatus approvalStatus,
            UUID reviewedBy,
            Instant reviewedAt
    ) {
    }
}
