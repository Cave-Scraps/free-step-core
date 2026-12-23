package com.cavescraps.fscore.booking.application;

import com.cavescraps.fscore.bff.BastionAuthClient.UserClaims;
import com.cavescraps.fscore.booking.api.dto.CustomerAcknowledgmentRequest;
import com.cavescraps.fscore.booking.api.dto.CustomerAcknowledgmentResponse;
import com.cavescraps.fscore.booking.api.dto.DeliveryAcknowledgmentRequest;
import com.cavescraps.fscore.booking.api.dto.PaymentVerificationRequest;
import com.cavescraps.fscore.luggage.entity.CustomerAcknowledgment;
import com.cavescraps.fscore.luggage.entity.CustomerAcknowledgment.PaymentTiming;
import com.cavescraps.fscore.luggage.entity.CustomerAcknowledgment.Stage;
import com.cavescraps.fscore.luggage.entity.CustomerAcknowledgment.Status;
import com.cavescraps.fscore.luggage.entity.Luggage;
import com.cavescraps.fscore.luggage.entity.LuggageAssignment;
import com.cavescraps.fscore.luggage.entity.LuggageAssignment.AssignmentStatus;
import com.cavescraps.fscore.luggage.entity.LuggageAssignment.LegType;
import com.cavescraps.fscore.luggage.entity.LuggagePayment;
import com.cavescraps.fscore.luggage.repository.CustomerAcknowledgmentRepository;
import com.cavescraps.fscore.luggage.repository.LuggageAssignmentRepository;
import com.cavescraps.fscore.luggage.repository.LuggagePaymentRepository;
import com.cavescraps.fscore.luggage.repository.LuggageRepository;
import com.cavescraps.fscore.payment.CavePaymentsClient;
import com.cavescraps.fscore.payment.CavePaymentsClient.PaymentResult;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class CustomerLifecycleService {

    private final LuggageRepository luggageRepository;
    private final LuggageAssignmentRepository assignmentRepository;
    private final CustomerAcknowledgmentRepository acknowledgmentRepository;
    private final LuggagePaymentRepository paymentRepository;
    private final CavePaymentsClient paymentsClient;
    private final Clock clock;

    public CustomerLifecycleService(
            LuggageRepository luggageRepository,
            LuggageAssignmentRepository assignmentRepository,
            CustomerAcknowledgmentRepository acknowledgmentRepository,
            LuggagePaymentRepository paymentRepository,
            CavePaymentsClient paymentsClient,
            Clock clock
    ) {
        this.luggageRepository = Objects.requireNonNull(luggageRepository);
        this.assignmentRepository = Objects.requireNonNull(assignmentRepository);
        this.acknowledgmentRepository = Objects.requireNonNull(acknowledgmentRepository);
        this.paymentRepository = Objects.requireNonNull(paymentRepository);
        this.paymentsClient = Objects.requireNonNull(paymentsClient);
        this.clock = Objects.requireNonNull(clock);
    }

    @Transactional
    public CustomerAcknowledgmentResponse acknowledgePickup(
            UUID luggageId,
            UUID customerId,
            UserClaims user,
            CustomerAcknowledgmentRequest request
    ) {
        request.validate();
        Luggage luggage = requireCustomerLuggage(luggageId, customerId);
        LuggageAssignment assignment = requireAssignment(
                luggageId, LegType.PICKUP, AssignmentStatus.AWAITING_CUSTOMER_ACKNOWLEDGMENT);
        CustomerAcknowledgment acknowledgment = requirePendingAcknowledgment(
                assignment, Stage.PICKUP, request.quoteVersion());
        LuggagePayment payment = requireQuote(luggageId, acknowledgment);
        Instant now = Instant.now(clock);

        if (!request.accepted()) {
            acknowledgment.reject(now);
            assignment.rejectCustomerAcknowledgment();
            return response(acknowledgment, payment, null);
        }

        acknowledgment.accept(request.paymentTiming(), now);
        assignment.recordCustomerAcknowledgment();
        PaymentResult order = null;
        if (request.paymentTiming() == PaymentTiming.PAY_NOW && payment.getQuotedAmountMinor() > 0) {
            order = createOrder(user, luggage, payment);
        }
        return response(acknowledgment, payment, order);
    }

    @Transactional
    public CustomerAcknowledgmentResponse acknowledgeDelivery(
            UUID luggageId,
            UUID customerId,
            UserClaims user,
            DeliveryAcknowledgmentRequest request
    ) {
        request.validate();
        Luggage luggage = requireCustomerLuggage(luggageId, customerId);
        LuggageAssignment assignment = requireAssignment(
                luggageId, LegType.DELIVERY, AssignmentStatus.AWAITING_CUSTOMER_ACKNOWLEDGMENT);
        CustomerAcknowledgment acknowledgment = requirePendingAcknowledgment(
                assignment, Stage.DELIVERY, request.quoteVersion());
        LuggagePayment payment = requireQuote(luggageId, acknowledgment);
        CustomerAcknowledgment pickupAcknowledgment = pickupAcknowledgment(luggageId, request.quoteVersion());

        if (!request.delivered()) {
            acknowledgment.reject(Instant.now(clock));
            assignment.rejectCustomerAcknowledgment();
            return response(acknowledgment, payment, null);
        }
        acknowledgment.accept(pickupAcknowledgment.getPaymentTiming(), Instant.now(clock));
        assignment.recordCustomerAcknowledgment();
        PaymentResult order = null;
        if (pickupAcknowledgment.getPaymentTiming() == PaymentTiming.PAY_ON_DROP
                && payment.getQuotedAmountMinor() > 0) {
            order = createOrder(user, luggage, payment);
        }
        return response(acknowledgment, payment, order);
    }

    @Transactional(readOnly = true)
    public CustomerAcknowledgmentResponse deliveryAcknowledgment(UUID luggageId, UUID customerId) {
        Luggage luggage = luggageRepository.findById(luggageId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Luggage booking not found"));
        if (!customerId.equals(luggage.getCustomerId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Booking belongs to another customer");
        }
        LuggageAssignment assignment = assignmentRepository
                .findAllByLuggage_IdAndLegTypeAndStatusIn(
                        luggageId,
                        LegType.DELIVERY,
                        List.of(
                                AssignmentStatus.AWAITING_CUSTOMER_ACKNOWLEDGMENT,
                                AssignmentStatus.CUSTOMER_ACKNOWLEDGED,
                                AssignmentStatus.CUSTOMER_ACKNOWLEDGMENT_REJECTED
                        ))
                .stream()
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.CONFLICT, "Delivery acknowledgment is not available"));
        CustomerAcknowledgment acknowledgment = acknowledgmentRepository
                .findFirstByAssignment_IdAndStageOrderByQuoteVersionDesc(assignment.getId(), Stage.DELIVERY)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.CONFLICT, "Delivery acknowledgment is not available"));
        LuggagePayment payment = paymentRepository.findByLuggage_Id(luggageId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "Pricing quote is unavailable"));
        return response(acknowledgment, payment, null);
    }

    @Transactional
    public CustomerAcknowledgmentResponse verifyPayment(
            UUID luggageId,
            UUID customerId,
            UserClaims user,
            PaymentVerificationRequest request
    ) {
        request.validate();
        requireCustomerLuggage(luggageId, customerId);
        LuggagePayment payment = paymentRepository.findByLuggage_Id(luggageId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "Pricing quote is unavailable"));
        Stage stage = request.stage();
        LuggageAssignment assignment = stage == Stage.PICKUP
                ? requireAssignment(luggageId, LegType.PICKUP, AssignmentStatus.CUSTOMER_ACKNOWLEDGED)
                : requireAssignment(luggageId, LegType.DELIVERY, AssignmentStatus.CUSTOMER_ACKNOWLEDGED);
        CustomerAcknowledgment acknowledgment = acknowledgmentRepository
                .findFirstByAssignment_IdAndStageOrderByQuoteVersionDesc(assignment.getId(), stage)
                .filter(row -> row.getStatus() == Status.ACCEPTED)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.CONFLICT, "Customer acknowledgment is required before payment"));
        if (stage == Stage.PICKUP && acknowledgment.getPaymentTiming() != PaymentTiming.PAY_NOW) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Pickup payment is not due at this stage");
        }
        if (stage == Stage.DELIVERY && acknowledgment.getPaymentTiming() != PaymentTiming.PAY_ON_DROP) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Delivery payment is not due at this stage");
        }
        if (!Objects.equals(payment.getProviderOrderId(), request.orderId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Payment order does not match this booking");
        }

        PaymentResult verified = paymentsClient.verify(
                user, luggageId.toString(), request.orderId(), request.paymentId(), request.signature());
        if (!Objects.equals(verified.providerOrderId(), request.orderId())
                || !Objects.equals(verified.providerPaymentId(), request.paymentId())) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Payment service returned mismatched references");
        }
        try {
            payment.recordProviderVerification(
                    verified.providerOrderId(),
                    verified.providerPaymentId(),
                    verified.status(),
                    verified.amountMinor(),
                    verified.currency()
            );
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Verified payment does not match the quote", ex);
        }
        return response(acknowledgment, payment, verified);
    }

    @Transactional
    public CustomerAcknowledgment createDeliveryAcknowledgment(Luggage luggage, LuggageAssignment assignment) {
        LuggagePayment payment = paymentRepository.findByLuggage_Id(luggage.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "Pricing quote is unavailable"));
        requireValidQuote(payment);
        CustomerAcknowledgment pickup = pickupAcknowledgment(luggage.getId(), payment.getPricingVersion());
        if (pickup.getPaymentTiming() == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Customer payment timing is missing");
        }
        return acknowledgmentRepository.findByAssignment_IdAndStageAndQuoteVersion(
                        assignment.getId(), Stage.DELIVERY, payment.getPricingVersion())
                .orElseGet(() -> acknowledgmentRepository.save(new CustomerAcknowledgment(
                        assignment,
                        Stage.DELIVERY,
                        payment.getPricingVersion(),
                        payment.getQuotedAmountMinor(),
                        payment.getCurrency()
                )));
    }

    private PaymentResult createOrder(UserClaims user, Luggage luggage, LuggagePayment payment) {
        PaymentResult order = paymentsClient.createOrder(
                user,
                luggage.getId().toString(),
                payment.getQuotedAmountMinor(),
                payment.getCurrency(),
                luggage.getReferenceCode()
        );
        try {
            payment.recordProviderOrder(
                    order.providerOrderId(), order.amountMinor(), order.currency());
        } catch (IllegalArgumentException | IllegalStateException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Payment order does not match the quote", ex);
        }
        return order;
    }

    private CustomerAcknowledgmentResponse response(
            CustomerAcknowledgment acknowledgment,
            LuggagePayment payment,
            PaymentResult providerResult
    ) {
        return new CustomerAcknowledgmentResponse(
                acknowledgment.getStage(),
                acknowledgment.getStatus(),
                acknowledgment.getQuoteVersion(),
                acknowledgment.getQuotedAmountMinor(),
                acknowledgment.getCurrency(),
                acknowledgment.getPaymentTiming(),
                providerResult == null ? null : providerResult.provider(),
                providerResult == null ? payment.getProviderOrderId() : providerResult.providerOrderId(),
                payment.getPaymentStatus().name(),
                acknowledgment.getRespondedAt()
        );
    }

    private Luggage requireCustomerLuggage(UUID luggageId, UUID customerId) {
        Objects.requireNonNull(customerId, "customerId must not be null");
        Luggage luggage = luggageRepository.findByIdForUpdate(luggageId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Luggage booking not found"));
        if (!customerId.equals(luggage.getCustomerId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Booking belongs to another customer");
        }
        if (luggage.isCancelled()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Luggage booking is cancelled");
        }
        return luggage;
    }

    private LuggageAssignment requireAssignment(UUID luggageId, LegType legType, AssignmentStatus status) {
        List<LuggageAssignment> assignments = assignmentRepository
                .findAllByLuggage_IdAndLegTypeAndStatusIn(luggageId, legType, List.of(status));
        if (assignments.size() != 1) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    assignments.isEmpty()
                            ? "Booking is not at the required acknowledgment stage"
                            : "Multiple active assignments exist");
        }
        return assignments.get(0);
    }

    private CustomerAcknowledgment requirePendingAcknowledgment(
            LuggageAssignment assignment,
            Stage stage,
            long quoteVersion
    ) {
        CustomerAcknowledgment acknowledgment = acknowledgmentRepository
                .findByAssignment_IdAndStageAndQuoteVersion(assignment.getId(), stage, quoteVersion)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "Quote version is stale"));
        if (acknowledgment.getStatus() != Status.PENDING) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Quote has already been acknowledged");
        }
        return acknowledgment;
    }

    private LuggagePayment requireQuote(UUID luggageId, CustomerAcknowledgment acknowledgment) {
        LuggagePayment payment = paymentRepository.findByLuggage_Id(luggageId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "Pricing quote is unavailable"));
        requireValidQuote(payment);
        if (payment.getPricingVersion() != acknowledgment.getQuoteVersion()
                || payment.getQuotedAmountMinor() != acknowledgment.getQuotedAmountMinor()
                || !payment.getCurrency().equals(acknowledgment.getCurrency())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Pricing quote changed; request a new acknowledgment");
        }
        return payment;
    }

    private static void requireValidQuote(LuggagePayment payment) {
        if (payment.getPricingVersion() < 1 || payment.getPaymentJson() == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Pricing quote is unavailable");
        }
    }

    private CustomerAcknowledgment pickupAcknowledgment(UUID luggageId, long quoteVersion) {
        LuggageAssignment pickup = assignmentRepository
                .findAllByLuggage_IdAndLegTypeAndStatusIn(
                        luggageId, LegType.PICKUP, List.of(AssignmentStatus.COMPLETED))
                .stream()
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "Pickup is not completed"));
        return acknowledgmentRepository
                .findByAssignment_IdAndStageAndQuoteVersion(pickup.getId(), Stage.PICKUP, quoteVersion)
                .filter(row -> row.getStatus() == Status.ACCEPTED)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.CONFLICT, "Accepted pickup acknowledgment is required"));
    }
}
