package com.cavescraps.fscore.guardian.earnings.application;

import com.cavescraps.fscore.guardian.application.GuardianService;
import com.cavescraps.fscore.guardian.earnings.api.dto.GuardianWithdrawalRequest;
import com.cavescraps.fscore.guardian.earnings.api.dto.GuardianWithdrawalResponse;
import com.cavescraps.fscore.common.api.dto.PageResponse;
import com.cavescraps.fscore.common.application.HistoryQuerySupport;
import com.cavescraps.fscore.guardian.earnings.entity.GuardianWithdrawal;
import com.cavescraps.fscore.guardian.earnings.entity.GuardianWithdrawal.Status;
import com.cavescraps.fscore.guardian.earnings.repository.GuardianEarningRepository;
import com.cavescraps.fscore.guardian.earnings.repository.GuardianWithdrawalRepository;
import com.cavescraps.fscore.guardian.repository.GuardianProfileRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class GuardianWithdrawalService {

    private static final List<Status> RESERVED_STATUSES = List.of(
            Status.PENDING_ADMIN,
            Status.APPROVED,
            Status.PAID
    );

    private final GuardianWithdrawalRepository guardianWithdrawalRepository;
    private final GuardianEarningRepository guardianEarningRepository;
    private final GuardianProfileRepository guardianProfileRepository;
    private final GuardianService guardianService;
    private final Clock clock;

    public GuardianWithdrawalService(
            GuardianWithdrawalRepository guardianWithdrawalRepository,
            GuardianEarningRepository guardianEarningRepository,
            GuardianProfileRepository guardianProfileRepository,
            GuardianService guardianService,
            Clock clock
    ) {
        this.guardianWithdrawalRepository = Objects.requireNonNull(
                guardianWithdrawalRepository, "guardianWithdrawalRepository must not be null");
        this.guardianEarningRepository = Objects.requireNonNull(
                guardianEarningRepository, "guardianEarningRepository must not be null");
        this.guardianProfileRepository = Objects.requireNonNull(
                guardianProfileRepository, "guardianProfileRepository must not be null");
        this.guardianService = Objects.requireNonNull(guardianService, "guardianService must not be null");
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
    }

    @Transactional
    public GuardianWithdrawalResponse requestWithdrawal(
            UUID guardianId,
            GuardianWithdrawalRequest request
    ) {
        Objects.requireNonNull(guardianId, "guardianId must not be null");
        if (request == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Withdrawal request is required");
        }
        try {
            request.validate();
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        }

        guardianProfileRepository.findByIdForUpdate(guardianId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.FORBIDDEN, "Guardian profile is required"));
        guardianService.requireApprovedGuardian(guardianId.toString());

        String currency = request.normalizedCurrency();
        long accruedAmount = guardianEarningRepository.sumAccruedAmount(guardianId, currency);
        long reservedAmount = guardianWithdrawalRepository.sumReservedAmount(
                guardianId, currency, RESERVED_STATUSES);
        long availableAmount = Math.subtractExact(accruedAmount, reservedAmount);
        if (availableAmount < 0) {
            throw new IllegalStateException("Reserved withdrawals exceed the Guardian's accrued earnings");
        }
        if (request.amountMinor() > availableAmount) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Withdrawal exceeds the available balance");
        }

        GuardianWithdrawalRequest.BankAccountDetails bankAccount = request.bankAccount();
        GuardianWithdrawal withdrawal = guardianWithdrawalRepository.save(new GuardianWithdrawal(
                guardianId,
                request.amountMinor(),
                currency,
                bankAccount == null ? null : bankAccount.accountHolderName(),
                bankAccount == null ? null : bankAccount.accountNumber(),
                bankAccount == null ? null : bankAccount.ifscCode(),
                request.normalizedUpiId(),
                Instant.now(clock)
        ));
        return toResponse(withdrawal);
    }

    @Transactional(readOnly = true)
    public PageResponse<GuardianWithdrawalResponse> withdrawalHistory(
            UUID guardianId,
            Status status,
            String currency,
            Instant from,
            Instant to,
            int page,
            int size
    ) {
        Objects.requireNonNull(guardianId, "guardianId must not be null");
        guardianService.requireApprovedGuardian(guardianId.toString());
        HistoryQuerySupport.validateDateRange(from, to);

        String normalizedCurrency = null;
        if (currency != null && !currency.isBlank()) {
            normalizedCurrency = currency.trim().toUpperCase(java.util.Locale.ROOT);
            if (!normalizedCurrency.matches("[A-Z]{3}")) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Currency must be a three-letter code");
            }
        }
        Page<GuardianWithdrawal> withdrawals = guardianWithdrawalRepository.findHistory(
                guardianId,
                status,
                normalizedCurrency,
                from,
                to,
                HistoryQuerySupport.pageable(page, size, "requestedAt")
        );
        return PageResponse.from(withdrawals.map(this::toResponse));
    }

    private GuardianWithdrawalResponse toResponse(GuardianWithdrawal withdrawal) {
        return new GuardianWithdrawalResponse(
                withdrawal.getId(),
                withdrawal.getAmountMinor(),
                withdrawal.getCurrency(),
                withdrawal.getStatus(),
                withdrawal.hasBankAccount(),
                withdrawal.hasUpiId(),
                withdrawal.getRequestedAt()
        );
    }
}
