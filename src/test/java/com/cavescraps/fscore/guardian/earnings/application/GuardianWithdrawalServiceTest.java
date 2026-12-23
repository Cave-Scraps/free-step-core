package com.cavescraps.fscore.guardian.earnings.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.cavescraps.fscore.guardian.application.GuardianService;
import com.cavescraps.fscore.guardian.earnings.api.dto.GuardianWithdrawalRequest;
import com.cavescraps.fscore.guardian.earnings.api.dto.GuardianWithdrawalResponse;
import com.cavescraps.fscore.guardian.earnings.entity.GuardianWithdrawal;
import com.cavescraps.fscore.guardian.earnings.repository.GuardianEarningRepository;
import com.cavescraps.fscore.guardian.earnings.repository.GuardianWithdrawalRepository;
import com.cavescraps.fscore.guardian.entity.GuardianProfile;
import com.cavescraps.fscore.guardian.repository.GuardianProfileRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class GuardianWithdrawalServiceTest {

    @Mock
    private GuardianWithdrawalRepository guardianWithdrawalRepository;

    @Mock
    private GuardianEarningRepository guardianEarningRepository;

    @Mock
    private GuardianProfileRepository guardianProfileRepository;

    @Mock
    private GuardianService guardianService;

    @Test
    void storesRequestAndReservesAmountAgainstAvailableAccruedBalance() {
        UUID guardianId = UUID.randomUUID();
        when(guardianProfileRepository.findByIdForUpdate(guardianId))
                .thenReturn(Optional.of(new GuardianProfile(guardianId)));
        when(guardianEarningRepository.sumAccruedAmount(guardianId, "INR")).thenReturn(10_000L);
        when(guardianWithdrawalRepository.sumReservedAmount(eq(guardianId), eq("INR"), anyList()))
                .thenReturn(2_500L);
        when(guardianWithdrawalRepository.save(any(GuardianWithdrawal.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        GuardianWithdrawalService service = new GuardianWithdrawalService(
                guardianWithdrawalRepository,
                guardianEarningRepository,
                guardianProfileRepository,
                guardianService,
                Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC)
        );
        GuardianWithdrawalRequest request = new GuardianWithdrawalRequest(
                7_500L, "inr", null, "guardian@okaxis");

        GuardianWithdrawalResponse response = service.requestWithdrawal(guardianId, request);

        assertEquals(7_500L, response.amountMinor());
        assertEquals("INR", response.currency());
        assertEquals(GuardianWithdrawal.Status.PENDING_ADMIN, response.status());
        assertFalse(response.bankAccountProvided());
        assertTrue(response.upiIdProvided());

        ArgumentCaptor<GuardianWithdrawal> captor = ArgumentCaptor.forClass(GuardianWithdrawal.class);
        verify(guardianWithdrawalRepository).save(captor.capture());
        assertEquals(guardianId, captor.getValue().getGuardianId());
        assertEquals("guardian@okaxis", captor.getValue().getUpiId());
        verify(guardianService).requireApprovedGuardian(guardianId.toString());
    }

    @Test
    void rejectsWithdrawalAboveAccruedBalanceAfterExistingRequestsAreReserved() {
        UUID guardianId = UUID.randomUUID();
        when(guardianProfileRepository.findByIdForUpdate(guardianId))
                .thenReturn(Optional.of(new GuardianProfile(guardianId)));
        when(guardianEarningRepository.sumAccruedAmount(guardianId, "INR")).thenReturn(10_000L);
        when(guardianWithdrawalRepository.sumReservedAmount(eq(guardianId), eq("INR"), anyList()))
                .thenReturn(2_500L);

        GuardianWithdrawalService service = new GuardianWithdrawalService(
                guardianWithdrawalRepository,
                guardianEarningRepository,
                guardianProfileRepository,
                guardianService,
                Clock.systemUTC()
        );
        GuardianWithdrawalRequest request = new GuardianWithdrawalRequest(
                7_501L, "INR", null, "guardian@okaxis");

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> service.requestWithdrawal(guardianId, request)
        );

        assertEquals(HttpStatus.CONFLICT, exception.getStatusCode());
    }
}
