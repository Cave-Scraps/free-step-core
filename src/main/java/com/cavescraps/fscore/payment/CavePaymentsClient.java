package com.cavescraps.fscore.payment;

import com.cavescraps.fscore.bff.BastionAuthClient.UserClaims;
import java.util.Objects;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;

@Component
public class CavePaymentsClient {

    private final RestClient restClient;

    public CavePaymentsClient(@Value("${cave-payments.base-url}") String baseUrl) {
        this.restClient = RestClient.builder()
                .baseUrl(requireNonBlank(baseUrl, "baseUrl").replaceAll("/+$", ""))
                .build();
    }

    public PaymentResult createOrder(
            UserClaims user,
            String businessReferenceId,
            long amountMinor,
            String currency,
            String receipt
    ) {
        CreateOrderRequest request = new CreateOrderRequest(
                businessReferenceId, amountMinor, currency, receipt);
        return execute(user, () -> restClient.post()
                .uri("/api/v1/payments/orders")
                .headers(headers -> setIdentityHeaders(headers, user))
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .retrieve()
                .body(PaymentResult.class));
    }

    public PaymentResult verify(
            UserClaims user,
            String businessReferenceId,
            String orderId,
            String paymentId,
            String signature
    ) {
        VerifyRequest request = new VerifyRequest(businessReferenceId, orderId, paymentId, signature);
        return execute(user, () -> restClient.post()
                .uri("/api/v1/payments/verify")
                .headers(headers -> setIdentityHeaders(headers, user))
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .retrieve()
                .body(PaymentResult.class));
    }

    private PaymentResult execute(UserClaims user, java.util.function.Supplier<PaymentResult> call) {
        Objects.requireNonNull(user, "user must not be null");
        try {
            requireNonBlank(user.tenantId(), "tenantId");
            requireNonBlank(user.appId(), "appId");
            PaymentResult result = call.get();
            if (result == null) {
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Payment service returned no response");
            }
            return result;
        } catch (RestClientResponseException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Payment service request failed", ex);
        } catch (RestClientException ex) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Payment service is unavailable", ex);
        }
    }

    private static void setIdentityHeaders(org.springframework.http.HttpHeaders headers, UserClaims user) {
        headers.set("X-Tenant-Id", requireNonBlank(user.tenantId(), "tenantId"));
        headers.set("X-App-Id", requireNonBlank(user.appId(), "appId"));
    }

    private static String requireNonBlank(String value, String name) {
        Objects.requireNonNull(value, name + " must not be null");
        String normalized = value.trim();
        if (normalized.isEmpty()) {
            throw new IllegalArgumentException(name + " must not be blank");
        }
        return normalized;
    }

    private record CreateOrderRequest(
            String businessReferenceId,
            long amountMinor,
            String currency,
            String receipt
    ) {
    }

    private record VerifyRequest(String businessReferenceId, String orderId, String paymentId, String signature) {
    }

    public record PaymentResult(
            String provider,
            String providerOrderId,
            String providerPaymentId,
            String status,
            long amountMinor,
            String currency,
            String receipt
    ) {
    }
}
