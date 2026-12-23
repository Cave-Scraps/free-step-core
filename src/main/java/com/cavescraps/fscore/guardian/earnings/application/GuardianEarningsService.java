package com.cavescraps.fscore.guardian.earnings.application;

import com.cavescraps.fscore.guardian.application.GuardianService;
import com.cavescraps.fscore.guardian.earnings.api.dto.GuardianEarningTransactionResponse;
import com.cavescraps.fscore.guardian.earnings.api.dto.GuardianEarningsResponse;
import com.cavescraps.fscore.guardian.earnings.api.dto.GuardianEarningsResponse.CurrencyBalance;
import com.cavescraps.fscore.guardian.earnings.entity.GuardianEarning;
import com.cavescraps.fscore.guardian.earnings.repository.GuardianEarningRepository;
import com.cavescraps.fscore.guardian.earnings.entity.GuardianEarning.Status;
import com.cavescraps.fscore.luggage.entity.Luggage;
import com.cavescraps.fscore.luggage.entity.LuggageAssignment;
import com.cavescraps.fscore.luggage.entity.LuggageAssignment.AssignmentStatus;
import com.cavescraps.fscore.luggage.entity.LuggageAssignment.LegType;
import com.cavescraps.fscore.luggage.entity.LuggagePayment;
import com.cavescraps.fscore.luggage.entity.LuggagePayment.PaymentStatus;
import com.cavescraps.fscore.luggage.repository.LuggageAssignmentRepository;
import com.cavescraps.fscore.luggage.repository.LuggageRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class GuardianEarningsService {

    private final GuardianEarningRepository guardianEarningRepository;
    private final LuggageRepository luggageRepository;
    private final LuggageAssignmentRepository luggageAssignmentRepository;
    private final GuardianService guardianService;
    private final Clock clock;
    private final BigDecimal shareRate;
    private final int shareBasisPoints;

    public GuardianEarningsService(
            GuardianEarningRepository guardianEarningRepository,
            LuggageRepository luggageRepository,
            LuggageAssignmentRepository luggageAssignmentRepository,
            GuardianService guardianService,
            Clock clock,
            @Value("${guardian.earnings.share:0.90}") BigDecimal shareRate
    ) {
        this.guardianEarningRepository = Objects.requireNonNull(
                guardianEarningRepository, "guardianEarningRepository must not be null");
        this.luggageRepository = Objects.requireNonNull(luggageRepository, "luggageRepository must not be null");
        this.luggageAssignmentRepository = Objects.requireNonNull(
                luggageAssignmentRepository, "luggageAssignmentRepository must not be null");
        this.guardianService = Objects.requireNonNull(guardianService, "guardianService must not be null");
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
        this.shareRate = validateShareRate(shareRate);
        this.shareBasisPoints = this.shareRate
                .movePointRight(4)
                .setScale(0, RoundingMode.UNNECESSARY)
                .intValueExact();
    }

    @Transactional(readOnly = true)
    public GuardianEarningsResponse summary(UUID guardianId) {
        guardianService.requireApprovedGuardian(guardianId.toString());
        List<CurrencyBalance> balances = guardianEarningRepository.findAccruedBalances(guardianId)
                .stream()
                .map(balance -> new CurrencyBalance(balance.getCurrency(), balance.getAmountMinor()))
                .toList();
        return new GuardianEarningsResponse(
                shareRate.movePointRight(2),
                balances,
                guardianEarningRepository.countByGuardianIdAndStatus(guardianId, Status.PENDING_PRICING),
                guardianEarningRepository.countByGuardianIdAndStatus(guardianId, Status.PENDING_PAYMENT)
        );
    }

    @Transactional(readOnly = true)
    public List<GuardianEarningTransactionResponse> transactions(UUID guardianId) {
        guardianService.requireApprovedGuardian(guardianId.toString());
        return guardianEarningRepository.findAllByGuardianIdOrderByRecordedAtDesc(guardianId)
                .stream()
                .map(this::toTransactionResponse)
                .toList();
    }

    @Transactional
    public void recordDeliveryCompletion(Luggage luggage, LuggageAssignment deliveryAssignment) {
        Objects.requireNonNull(luggage, "luggage must not be null");
        Objects.requireNonNull(deliveryAssignment, "deliveryAssignment must not be null");
        if (luggage.getActualDeliveryTime() == null
                || deliveryAssignment.getLegType() != LegType.DELIVERY
                || deliveryAssignment.getStatus() != AssignmentStatus.COMPLETED) {
            throw new IllegalArgumentException("A completed delivery is required to record Guardian earnings");
        }
        if (guardianEarningRepository.findByLuggage_Id(luggage.getId()).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Guardian earnings already exist for this booking");
        }
        guardianEarningRepository.save(createEarning(luggage, deliveryAssignment, Instant.now(clock)));
    }

    @Transactional
    public void reconcileCompletedDelivery(UUID luggageId) {
        Luggage luggage = luggageRepository.findByIdForUpdate(luggageId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Luggage booking not found"));
        if (luggage.getActualDeliveryTime() == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Luggage has not been delivered");
        }
        List<LuggageAssignment> completedDeliveries = luggageAssignmentRepository
                .findAllByLuggage_IdAndLegTypeAndStatusIn(
                        luggageId, LegType.DELIVERY, List.of(AssignmentStatus.COMPLETED));
        if (completedDeliveries.size() != 1) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Exactly one completed delivery assignment is required");
        }

        LuggageAssignment deliveryAssignment = completedDeliveries.get(0);
        GuardianEarning earning = guardianEarningRepository.findByLuggage_Id(luggageId)
                .orElseGet(() -> new GuardianEarning(
                        luggage,
                        deliveryAssignment,
                        deliveryAssignment.getGuardianId(),
                        shareBasisPoints,
                        null,
                        null,
                        false,
                        Instant.now(clock)
                ));
        PaymentDetails paymentDetails = paymentDetails(luggage);
        earning.reconcile(
                paymentDetails.serviceFeesAmountMinor(),
                paymentDetails.currency(),
                paymentDetails.paymentCaptured()
        );
        guardianEarningRepository.save(earning);
    }

    private GuardianEarning createEarning(Luggage luggage, LuggageAssignment deliveryAssignment, Instant recordedAt) {
        PaymentDetails paymentDetails = paymentDetails(luggage);
        return new GuardianEarning(
                luggage,
                deliveryAssignment,
                deliveryAssignment.getGuardianId(),
                shareBasisPoints,
                paymentDetails.serviceFeesAmountMinor(),
                paymentDetails.currency(),
                paymentDetails.paymentCaptured(),
                recordedAt
        );
    }

    private PaymentDetails paymentDetails(Luggage luggage) {
        LuggagePayment payment = luggage.getPayment();
        if (payment == null) {
            return new PaymentDetails(null, null, false);
        }
        Long serviceFeesAmountMinor = payment.getServiceFeesMinor();
        return new PaymentDetails(
                serviceFeesAmountMinor,
                serviceFeesAmountMinor == null ? null : payment.getCurrency(),
                payment.getPaymentStatus() == PaymentStatus.CAPTURED
        );
    }

    private GuardianEarningTransactionResponse toTransactionResponse(GuardianEarning earning) {
        return new GuardianEarningTransactionResponse(
                earning.getId(),
                earning.getLuggage().getId(),
                earning.getDeliveryAssignment().getId(),
                earning.getShareBasisPoints(),
                earning.getServiceFeesAmountMinor(),
                earning.getCurrency(),
                earning.getEarningAmountMinor(),
                earning.getStatus(),
                earning.getRecordedAt()
        );
    }

    private BigDecimal validateShareRate(BigDecimal rate) {
        Objects.requireNonNull(rate, "guardian earnings share must not be null");
        BigDecimal normalized = rate.stripTrailingZeros();
        if (rate.signum() < 0
                || rate.compareTo(BigDecimal.ONE) > 0
                || normalized.scale() > 4) {
            throw new IllegalArgumentException(
                    "guardian.earnings.share must be between 0 and 1 with at most four decimal places");
        }
        return rate;
    }

    private record PaymentDetails(Long serviceFeesAmountMinor, String currency, boolean paymentCaptured) {
    }
}
