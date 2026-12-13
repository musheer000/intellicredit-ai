package com.intellicredit.service;

import com.intellicredit.domain.LoanStatus;
import com.intellicredit.dto.LoanDtos.DecisionRequest;
import com.intellicredit.dto.LoanDtos.LoanResponse;
import org.springframework.stereotype.Service;

/**
 * Multi-Engine Straight-Through Processing (STP) Auto-Underwriting Service.
 * Evaluates CreditScoringEngine, FraudDetectionEngine, AmortizationEngine (+200bps stress),
 * and ExpectedLossEngine (Basel III RAROC) against POL-CR-101 & POL-DTI-204.
 */
@Service
public class AutoUnderwritingService {

    private final LoanService loanService;
    private final AmortizationEngine amortizationEngine;
    private final ExpectedLossEngine expectedLossEngine;

    public AutoUnderwritingService(
            LoanService loanService,
            AmortizationEngine amortizationEngine,
            ExpectedLossEngine expectedLossEngine) {
        this.loanService = loanService;
        this.amortizationEngine = amortizationEngine;
        this.expectedLossEngine = expectedLossEngine;
    }

    public LoanResponse evaluateAndDecide(Long loanId, String actorEmail) {
        LoanResponse loan = loanService.getLoanById(loanId);
        if (loan.status() == LoanStatus.APPROVED || loan.status() == LoanStatus.REJECTED || loan.status() == LoanStatus.CANCELLED) {
            throw new IllegalArgumentException("Loan #" + loanId + " is already finalized (" + loan.status() + ")");
        }

        AmortizationEngine.SimulationResult stress = amortizationEngine.simulate(
                loan.requestedAmount(),
                loan.termMonths(),
                loan.loanPurpose(),
                loan.annualIncome(),
                loan.creditScore()
        );
        ExpectedLossEngine.RiskSimulationResult risk = expectedLossEngine.simulate(loan);

        LoanStatus targetStatus;
        String rationale;

        if (loan.creditScore() >= 700
                && loan.intelliScore() >= 80
                && "CLEAR".equals(loan.fraudVerdict())
                && stress.passesStressTest()
                && "CAPITAL_EFFICIENT".equals(risk.capitalVerdict())) {
            targetStatus = LoanStatus.APPROVED;
            rationale = String.format(
                    "STP Auto-Approved: CreditIndex=%d (%s), Fraud=CLEAR, StressedDTI=%.1f%% (<=43%%), RAROC=%.1f%% (%s) [POL-CR-101, POL-DTI-204].",
                    loan.intelliScore(), loan.riskGrade(), stress.stressedDtiPercent(), risk.rarocPercent(), risk.capitalVerdict()
            );
        } else if ("HIGH_FRAUD_RISK".equals(loan.fraudVerdict()) || loan.intelliScore() < 45) {
            targetStatus = LoanStatus.REJECTED;
            rationale = String.format(
                    "STP Auto-Declined: CreditIndex=%d, Fraud=%s (%s), CapitalVerdict=%s.",
                    loan.intelliScore(), loan.fraudVerdict(), loan.fraudFlags(), risk.capitalVerdict()
            );
        } else {
            targetStatus = LoanStatus.UNDER_REVIEW;
            rationale = String.format(
                    "STP Routed to Human Underwriter: CreditIndex=%d, Fraud=%s, StressedDTI=%.1f%%, RAROC=%.1f%%.",
                    loan.intelliScore(), loan.fraudVerdict(), stress.stressedDtiPercent(), risk.rarocPercent()
            );
        }

        return loanService.decideLoan(loanId, new DecisionRequest(targetStatus, rationale), actorEmail);
    }
}
