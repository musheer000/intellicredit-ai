package com.intellicredit.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import com.intellicredit.domain.LoanStatus;
import com.intellicredit.dto.LoanDtos.DecisionRequest;
import com.intellicredit.dto.LoanDtos.LoanResponse;
import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AutoUnderwritingServiceTest {

    @Mock
    private LoanService loanService;

    private final CreditScoringEngine scoringEngine = new CreditScoringEngine();
    private final AmortizationEngine amortizationEngine = new AmortizationEngine(scoringEngine);
    private final ExpectedLossEngine expectedLossEngine = new ExpectedLossEngine();

    @Test
    void primeClearCapitalEfficientLoan_isAutoApproved() {
        AutoUnderwritingService service = new AutoUnderwritingService(loanService, amortizationEngine, expectedLossEngine);
        LoanResponse prime = new LoanResponse(
                10L, 1L, "Alex", "alex@test.com", null, null,
                new BigDecimal("35000.00"), 36, "SME Equipment Expansion",
                new BigDecimal("140000.00"), 780, 90, "AAA",
                new BigDecimal("9.10"), new BigDecimal("6.25"), "AUTO_APPROVE",
                0, "CLEAR", "NONE", LoanStatus.SUBMITTED,
                null, null, null, Instant.now(), Instant.now()
        );
        when(loanService.getLoanById(10L)).thenReturn(prime);
        when(loanService.decideLoan(eq(10L), any(DecisionRequest.class), eq("officer@test.com"))).thenReturn(prime);

        service.evaluateAndDecide(10L, "officer@test.com");

        ArgumentCaptor<DecisionRequest> captor = ArgumentCaptor.forClass(DecisionRequest.class);
        verify(loanService).decideLoan(eq(10L), captor.capture(), eq("officer@test.com"));
        assertThat(captor.getValue().status()).isEqualTo(LoanStatus.APPROVED);
        assertThat(captor.getValue().decisionNotes()).contains("STP Auto-Approved");
    }

    @Test
    void highFraudRiskLoan_isAutoRejected() {
        AutoUnderwritingService service = new AutoUnderwritingService(loanService, amortizationEngine, expectedLossEngine);
        LoanResponse risky = new LoanResponse(
                11L, 2L, "Risk", "risk@test.com", null, null,
                new BigDecimal("200000.00"), 24, "Personal",
                new BigDecimal("50000.00"), 520, 30, "HIGH_RISK",
                new BigDecimal("60.00"), new BigDecimal("17.90"), "DECLINE_RISK",
                85, "HIGH_FRAUD_RISK", "INCOME_CREDIT_ANOMALY", LoanStatus.SUBMITTED,
                null, null, null, Instant.now(), Instant.now()
        );
        when(loanService.getLoanById(11L)).thenReturn(risky);
        when(loanService.decideLoan(eq(11L), any(DecisionRequest.class), eq("officer@test.com"))).thenReturn(risky);

        service.evaluateAndDecide(11L, "officer@test.com");

        ArgumentCaptor<DecisionRequest> captor = ArgumentCaptor.forClass(DecisionRequest.class);
        verify(loanService).decideLoan(eq(11L), captor.capture(), eq("officer@test.com"));
        assertThat(captor.getValue().status()).isEqualTo(LoanStatus.REJECTED);
        assertThat(captor.getValue().decisionNotes()).contains("STP Auto-Declined");
    }
}
