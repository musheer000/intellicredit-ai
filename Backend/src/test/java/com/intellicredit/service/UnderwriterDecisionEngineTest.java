package com.intellicredit.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.intellicredit.client.ResilientMlGateway;
import com.intellicredit.domain.LoanStatus;
import com.intellicredit.dto.LoanDtos.LoanResponse;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class UnderwriterDecisionEngineTest {

    @Test
    void evaluatesDeepDivePrimeDealAndEscalatesLargeExposure() {
        CreditAppraisalEngine appraisalEngine = new CreditAppraisalEngine();
        ExpectedLossEngine expectedLossEngine = new ExpectedLossEngine();
        ResilientMlGateway mlGateway = mock(ResilientMlGateway.class);

        when(mlGateway.runUnderwriterDeepDive(anyMap())).thenReturn(Map.of(
                "source", "python-ml-underwriter-ensemble",
                "basePdPct", 1.45,
                "forensicSignals", List.of("No forensic anomalies or circular trading flags detected."),
                "pricingBreakdown", Map.of(
                        "costOfFundsPct", 6.50,
                        "expectedLossSpreadPct", 0.65,
                        "capitalChargePct", 0.85,
                        "targetMarginPct", 1.75,
                        "riskAdjustedAprPct", 9.75
                ),
                "stressMatrix", List.of(
                        Map.of("scenario", "Base Case", "stressedDscr", 3.47, "stressedPdPct", 1.45, "grade", "AAA", "passesDscr", true),
                        Map.of("scenario", "Revenue Shock (-20% Rev / +200bps)", "stressedDscr", 2.61, "stressedPdPct", 2.15, "grade", "AA", "passesDscr", true)
                )
        ));

        UnderwriterDecisionEngine engine = new UnderwriterDecisionEngine(appraisalEngine, expectedLossEngine, mlGateway);

        LoanResponse primeLoan = new LoanResponse(
                101L, 10L, "Apex Precision Pvt Ltd", "apex@example.com", 2L, "Priya Nair",
                new BigDecimal("45000.00"), 36, "Working Capital & CNC Machinery",
                new BigDecimal("120000.00"), 770, 89, "AAA",
                new BigDecimal("18.50"), new BigDecimal("7.50"), "APPROVE",
                5, "CLEAR", "NONE", LoanStatus.UNDER_REVIEW,
                null, null, null, Instant.now(), Instant.now()
        );

        UnderwriterDecisionEngine.WorkbenchRequest req = engine.defaultRequest(primeLoan, "DEEP_DIVE");
        UnderwriterDecisionEngine.WorkbenchReport report = engine.evaluate(primeLoan, req);

        assertEquals("DEEP_DIVE", report.mode());
        assertEquals("APPROVE", report.recommendedAction());
        assertFalse(report.committeeEscalationRequired());
        assertEquals(9.75, report.riskAdjustedAprPct());
        assertTrue(report.policyDeviations().isEmpty());
        assertTrue(report.underwritingNoteDraft().contains("UNDERWRITING DECISION NOTE (DEEP_DIVE MODE)"));

        // Large exposure (> $250k) must require Credit Committee escalation
        LoanResponse largeLoan = new LoanResponse(
                102L, 11L, "Mega Infra Corp", "mega@example.com", 2L, "Priya Nair",
                new BigDecimal("350000.00"), 60, "Project Finance",
                new BigDecimal("850000.00"), 760, 86, "AA",
                new BigDecimal("22.00"), new BigDecimal("8.25"), "APPROVE",
                5, "CLEAR", "NONE", LoanStatus.UNDER_REVIEW,
                null, null, null, Instant.now(), Instant.now()
        );
        UnderwriterDecisionEngine.WorkbenchReport largeReport = engine.evaluate(largeLoan, engine.defaultRequest(largeLoan, "DEEP_DIVE"));
        assertEquals("ESCALATE_COMMITTEE", largeReport.recommendedAction());
        assertTrue(largeReport.committeeEscalationRequired());
    }
}
