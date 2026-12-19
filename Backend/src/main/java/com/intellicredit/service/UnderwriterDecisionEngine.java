package com.intellicredit.service;

import com.intellicredit.client.ResilientMlGateway;
import com.intellicredit.dto.LoanDtos.LoanResponse;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

/**
 * Dual-Mode Underwriter Decision & AI/ML Workbench Engine:
 * - STANDARD (Top-Level Core Underwriter): completeness, bureau, FOIR/DTI, LTV, policy gates, concise note.
 * - DEEP_DIVE (Advanced Commercial Underwriter): facility structuring, risk-based pricing (PD/LGD/RAROC),
 *   3-scenario DSCR/PD stress matrix, forensic circular-trading checks, deviation control & committee escalation.
 */
@Service
public class UnderwriterDecisionEngine {

    private final CreditAppraisalEngine creditAppraisalEngine;
    private final ExpectedLossEngine expectedLossEngine;
    private final ResilientMlGateway resilientMlGateway;

    public UnderwriterDecisionEngine(
            CreditAppraisalEngine creditAppraisalEngine,
            ExpectedLossEngine expectedLossEngine,
            ResilientMlGateway resilientMlGateway) {
        this.creditAppraisalEngine = creditAppraisalEngine;
        this.expectedLossEngine = expectedLossEngine;
        this.resilientMlGateway = resilientMlGateway;
    }

    public record WorkbenchRequest(
            String mode, // "STANDARD" or "DEEP_DIVE"
            boolean kycVerified,
            boolean incomeDocsVerified,
            boolean bankStatementVerified,
            double ebitdaUsd,
            double annualDebtServiceUsd,
            double annualInterestExpenseUsd,
            double totalOutsideLiabilitiesUsd,
            double tangibleNetWorthUsd,
            double gstTurnoverUsd,
            double bankCreditsUsd,
            double itrIncomeUsd,
            String collateralType,
            double collateralMarketValueUsd,
            boolean cersaiRegistered,
            boolean titleClear,
            int overdueDays,
            String sectorName,
            double borrowerGroupExposureUsd,
            String deviationJustification
    ) {}

    public record PolicyGate(
            String code,
            String label,
            boolean passed,
            String detail
    ) {}

    public record WorkbenchReport(
            Long loanId,
            String mode,
            String recommendedAction, // APPROVE, CONDITIONAL_APPROVE, COUNTER_OFFER, ESCALATE_COMMITTEE, DECLINE
            boolean committeeEscalationRequired,
            String escalationReason,
            String recommendedFacilityType,
            double recommendedAmountUsd,
            int recommendedTermMonths,
            double riskAdjustedAprPct,
            String internalRiskRating,
            double expectedCreditLossUsd,
            double rarocPercent,
            List<PolicyGate> policyGates,
            List<String> policyDeviations,
            List<String> forensicSignals,
            List<String> covenantsAndConditions,
            Map<String, Object> pricingBreakdown,
            List<Map<String, Object>> stressMatrix,
            String mlSource,
            double mlBasePdPct,
            String underwritingNoteDraft,
            String humanSignOffStatement,
            String generatedAt
    ) {}

    public WorkbenchRequest defaultRequest(LoanResponse loan, String mode) {
        Map<String, Object> d = creditAppraisalEngine.defaultRequestFromLoan(loan);
        return new WorkbenchRequest(
                mode != null && "STANDARD".equalsIgnoreCase(mode) ? "STANDARD" : "DEEP_DIVE",
                true,
                true,
                true,
                ((Number) d.get("ebitdaUsd")).doubleValue(),
                ((Number) d.get("annualDebtServiceUsd")).doubleValue(),
                ((Number) d.get("annualInterestExpenseUsd")).doubleValue(),
                ((Number) d.get("totalOutsideLiabilitiesUsd")).doubleValue(),
                ((Number) d.get("tangibleNetWorthUsd")).doubleValue(),
                ((Number) d.get("gstTurnoverUsd")).doubleValue(),
                ((Number) d.get("bankCreditsUsd")).doubleValue(),
                ((Number) d.get("itrIncomeUsd")).doubleValue(),
                "MACHINERY",
                loan.requestedAmount().doubleValue() * 1.85,
                true,
                true,
                0,
                inferSector(loan.loanPurpose()),
                loan.requestedAmount().doubleValue(),
                ""
        );
    }

    @SuppressWarnings("unchecked")
    public WorkbenchReport evaluate(LoanResponse loan, WorkbenchRequest req) {
        String mode = (req.mode() != null && "STANDARD".equalsIgnoreCase(req.mode())) ? "STANDARD" : "DEEP_DIVE";
        double amount = loan.requestedAmount().doubleValue();
        double dti = loan.estimatedDtiPercent() != null ? loan.estimatedDtiPercent().doubleValue() : 25.0;
        int creditScore = loan.creditScore() != null ? loan.creditScore() : 700;

        // 1. Run Appraisal & Expected Loss (PD/LGD/RAROC)
        CreditAppraisalEngine.AppraisalReport appraisal = creditAppraisalEngine.evaluate(
                loan,
                new CreditAppraisalEngine.AppraisalRequest(
                        req.ebitdaUsd(),
                        req.annualDebtServiceUsd(),
                        req.annualInterestExpenseUsd(),
                        req.totalOutsideLiabilitiesUsd(),
                        req.tangibleNetWorthUsd(),
                        req.gstTurnoverUsd(),
                        req.bankCreditsUsd(),
                        req.itrIncomeUsd(),
                        req.collateralType(),
                        req.collateralMarketValueUsd(),
                        req.cersaiRegistered(),
                        req.titleClear(),
                        req.overdueDays(),
                        req.deviationJustification(),
                        "Maintain DSCR >= 1.25x & quarterly GST-3B"
                )
        );
        ExpectedLossEngine.RiskSimulationResult risk = expectedLossEngine.simulate(loan);

        // 2. Call Python ML Underwriter Deep-Dive (with deterministic Java fallback)
        Map<String, Object> mlPayload = new java.util.HashMap<>();
        mlPayload.put("amount", amount);
        mlPayload.put("tenureMonths", loan.termMonths());
        mlPayload.put("annualIncome", loan.annualIncome().doubleValue());
        mlPayload.put("creditScore", creditScore);
        mlPayload.put("debtToIncomeRatio", dti);
        mlPayload.put("loanType", inferLoanType(loan.loanPurpose()));
        mlPayload.put("ebitdaUsd", req.ebitdaUsd());
        mlPayload.put("annualDebtServiceUsd", Math.max(req.annualDebtServiceUsd(), 1.0));
        mlPayload.put("gstTurnoverUsd", req.gstTurnoverUsd());
        mlPayload.put("bankCreditsUsd", req.bankCreditsUsd());
        mlPayload.put("itrIncomeUsd", req.itrIncomeUsd());
        mlPayload.put("collateralMarketValueUsd", req.collateralMarketValueUsd());
        mlPayload.put("lgdPct", risk.lossGivenDefaultPct().doubleValue());

        Map<String, Object> mlDeep = resilientMlGateway.runUnderwriterDeepDive(mlPayload);

        String mlSource = String.valueOf(mlDeep.getOrDefault("source", "java-underwriter-ml-fallback"));
        double mlBasePd = toDouble(mlDeep.get("basePdPct"), risk.probabilityOfDefaultPct().doubleValue());
        Map<String, Object> pricingBreakdown = mlDeep.get("pricingBreakdown") instanceof Map<?, ?> m
                ? (Map<String, Object>) m
                : Map.of("riskAdjustedAprPct", loan.recommendedApr().doubleValue());
        double riskApr = toDouble(pricingBreakdown.get("riskAdjustedAprPct"), loan.recommendedApr().doubleValue());

        List<Map<String, Object>> stressMatrix = mlDeep.get("stressMatrix") instanceof List<?> l
                ? (List<Map<String, Object>>) l
                : List.of();

        List<String> forensicSignals = new ArrayList<>();
        if (mlDeep.get("forensicSignals") instanceof List<?> fs) {
            for (Object item : fs) {
                forensicSignals.add(String.valueOf(item));
            }
        }

        // 3. Policy Gates (Top-Level & Commercial)
        boolean docsComplete = req.kycVerified() && req.incomeDocsVerified() && req.bankStatementVerified();
        boolean bureauOk = creditScore >= 680;
        boolean foirOk = dti <= 50.0;
        boolean fraudOk = !"HIGH_FRAUD_RISK".equals(loan.fraudVerdict());
        boolean dscrOk = appraisal.dscr() >= 1.25;
        boolean ltvOk = "NONE".equalsIgnoreCase(req.collateralType()) || appraisal.ltvPercent() <= 85.0;
        boolean securityOk = "NONE".equalsIgnoreCase(req.collateralType()) || (req.cersaiRegistered() && req.titleClear());

        List<PolicyGate> gates = new ArrayList<>();
        gates.add(new PolicyGate("KYC-DOC-01", "KYC & Income/Bank Completeness", docsComplete,
                docsComplete ? "KYC, income & bank statements verified." : "Missing KYC or bank/income verification."));
        gates.add(new PolicyGate("POL-CR-101", "Bureau Score (>= 680)", bureauOk,
                "Bureau Score: " + creditScore + " (Policy min: 680)."));
        gates.add(new PolicyGate("RBI-FOIR-50", "Repayment Capacity (FOIR/DTI <= 50%)", foirOk,
                "Estimated DTI/FOIR: " + round2(dti) + "% (Max 50%)."));
        gates.add(new PolicyGate("SEC-LTV-85", "Collateral LTV & Security Perfection", ltvOk && securityOk,
                "NONE".equalsIgnoreCase(req.collateralType())
                        ? "Unsecured cash-flow facility."
                        : String.format("LTV %.1f%% | %s", appraisal.ltvPercent(), appraisal.securityPerfectionStatus())));
        gates.add(new PolicyGate("FRD-SHIELD", "Fraud & Earnings Reconciliation", fraudOk && appraisal.gstBankVariancePct() <= 15.0,
                String.format("Fraud=%s | GST-Bank-ITR variance %.1f%%", loan.fraudVerdict(), appraisal.gstBankVariancePct())));
        if ("DEEP_DIVE".equals(mode)) {
            gates.add(new PolicyGate("COM-DSCR-125", "Commercial DSCR (>= 1.25x)", dscrOk,
                    "DSCR: " + appraisal.dscr() + "x | ICR: " + appraisal.icr() + "x | TOL/TNW: " + appraisal.tolToTnw() + "x"));
        }

        // 4. Policy Deviations & Concentration / Committee Escalation
        List<String> deviations = new ArrayList<>();
        if (!bureauOk) deviations.add("DEV-BUR-01: Credit score " + creditScore + " below standard 680 cutoff.");
        if (!foirOk) deviations.add("DEV-FOIR-02: FOIR/DTI " + round2(dti) + "% exceeds 50% RBI prudent ceiling.");
        if ("DEEP_DIVE".equals(mode) && !dscrOk) deviations.add("DEV-DSCR-03: DSCR " + appraisal.dscr() + "x below 1.25x threshold.");
        if (!ltvOk) deviations.add("DEV-LTV-04: Collateral LTV " + appraisal.ltvPercent() + "% exceeds 85% policy cap.");
        if (appraisal.gstBankVariancePct() > 15.0) {
            deviations.add("DEV-EARN-05: GST/Bank/ITR divergence (" + appraisal.gstBankVariancePct() + "%) requires forensic sign-off.");
        }
        if (req.borrowerGroupExposureUsd() > 250_000.0) {
            deviations.add("DEV-CONC-06: Group exposure $" + Math.round(req.borrowerGroupExposureUsd()) + " exceeds $250k branch limit.");
        }

        boolean committeeEscalation = amount > 250_000.0 || req.borrowerGroupExposureUsd() > 250_000.0 || deviations.size() >= 2;
        String escalationReason = committeeEscalation
                ? (amount > 250_000.0 || req.borrowerGroupExposureUsd() > 250_000.0
                        ? "Exposure exceeds $250,000 branch sanction limit — Credit Committee sign-off required."
                        : "Multiple policy deviations (" + deviations.size() + ") require Senior Credit Committee approval.")
                : "Within delegated individual Underwriter sanction authority.";

        // 5. Decision Recommendation
        String recommendedAction;
        if (!fraudOk || req.overdueDays() >= 60 || creditScore < 540) {
            recommendedAction = "DECLINE";
        } else if (committeeEscalation) {
            recommendedAction = "ESCALATE_COMMITTEE";
        } else if (!docsComplete || !securityOk || !deviations.isEmpty()) {
            recommendedAction = deviations.size() == 1 && foirOk ? "CONDITIONAL_APPROVE" : "COUNTER_OFFER";
        } else {
            recommendedAction = "APPROVE";
        }

        // 6. Covenants & Conditions
        List<String> covenants = new ArrayList<>(appraisal.preDisbursementConditions());
        if (!docsComplete) {
            covenants.add("Complete pending KYC / 6-month bank statement & ITR verification prior to disbursal.");
        }
        if ("DEEP_DIVE".equals(mode)) {
            covenants.add("Financial Covenant: Maintain DSCR >= 1.25x and TOL/TNW <= 3.0x tested quarterly.");
            covenants.add("Information Covenant: Submit quarterly GSTR-3B & annual audited financials within 90 days of FY close.");
        }

        String facilityType = recommendFacilityType(loan.loanPurpose(), req.collateralType());
        String noteDraft = buildUnderwritingNote(loan, mode, recommendedAction, facilityType, riskApr, appraisal, risk, mlBasePd, deviations, escalationReason, req.deviationJustification());

        return new WorkbenchReport(
                loan.id(),
                mode,
                recommendedAction,
                committeeEscalation,
                escalationReason,
                facilityType,
                amount,
                loan.termMonths(),
                riskApr,
                appraisal.internalRating(),
                risk.expectedCreditLoss().doubleValue(),
                risk.rarocPercent().doubleValue(),
                gates,
                deviations,
                forensicSignals,
                covenants,
                pricingBreakdown,
                stressMatrix,
                mlSource,
                mlBasePd,
                noteDraft,
                "Human-in-the-Loop Guarantee: AI/ML outputs are advisory only. Final sanction, pricing, and exception sign-off rest exclusively with the authorized Underwriter / Credit Committee.",
                Instant.now().toString()
        );
    }

    private String buildUnderwritingNote(
            LoanResponse loan,
            String mode,
            String action,
            String facilityType,
            double riskApr,
            CreditAppraisalEngine.AppraisalReport appraisal,
            ExpectedLossEngine.RiskSimulationResult risk,
            double mlPd,
            List<String> deviations,
            String escalationReason,
            String deviationJustification) {
        StringBuilder sb = new StringBuilder();
        sb.append("UNDERWRITING DECISION NOTE (").append(mode).append(" MODE) — LOAN #").append(loan.id()).append("\n");
        sb.append("Applicant: ").append(loan.applicantName()).append(" | Facility: ").append(facilityType)
                .append(" | Amount: $").append(loan.requestedAmount()).append(" (").append(loan.termMonths()).append("m)\n");
        sb.append("Recommended Action: ").append(action).append(" | Risk-Adjusted APR: ").append(riskApr).append("%\n");
        sb.append(String.format("Metrics: Bureau=%d | IntelliScore=%d | ML PD=%.2f%% | Basel ECL=$%s | RAROC=%s%%\n",
                loan.creditScore(), loan.intelliScore(), mlPd, risk.expectedCreditLoss(), risk.rarocPercent()));
        if ("DEEP_DIVE".equals(mode)) {
            sb.append(String.format("Commercial Ratios: DSCR=%.2fx | ICR=%.2fx | TOL/TNW=%.2fx | Earnings=%s | Security=%s\n",
                    appraisal.dscr(), appraisal.icr(), appraisal.tolToTnw(), appraisal.earningsQualityVerdict(), appraisal.securityPerfectionStatus()));
        }
        sb.append("Policy Deviations: ").append(deviations.isEmpty() ? "None" : String.join(" ; ", deviations)).append("\n");
        if (deviationJustification != null && !deviationJustification.isBlank()) {
            sb.append("Underwriter Exception Justification: ").append(deviationJustification.trim()).append("\n");
        }
        sb.append("Authority / Escalation: ").append(escalationReason);
        return sb.toString();
    }

    private String recommendFacilityType(String purpose, String collateralType) {
        String p = purpose != null ? purpose.toUpperCase() : "";
        if (p.contains("WORKING") || p.contains("INVENTORY")) return "Working Capital Term / CC Facility";
        if (p.contains("HOME") || p.contains("MORTGAGE")) return "Secured Mortgage / LAP";
        if (p.contains("AUTO") || p.contains("VEHICLE")) return "Secured Equipment / Vehicle Loan";
        return "NONE".equalsIgnoreCase(collateralType) ? "Unsecured Business/Personal Term Loan" : "Secured Commercial Term Loan";
    }

    private String inferLoanType(String purpose) {
        if (purpose == null) return "BUSINESS";
        String p = purpose.toUpperCase();
        if (p.contains("HOME") || p.contains("MORTGAGE") || p.contains("HOUSE")) return "HOME";
        if (p.contains("AUTO") || p.contains("CAR") || p.contains("VEHICLE")) return "AUTO";
        if (p.contains("EDU") || p.contains("TUITION")) return "EDUCATION";
        if (p.contains("PERSONAL")) return "PERSONAL";
        return "BUSINESS";
    }

    private String inferSector(String purpose) {
        if (purpose == null) return "MSME Services";
        String p = purpose.toUpperCase();
        if (p.contains("CNC") || p.contains("MACHINERY") || p.contains("MANUFACT")) return "Precision Manufacturing & MSME";
        if (p.contains("WORKING") || p.contains("TRADE")) return "Wholesale & Working Capital";
        if (p.contains("HOME") || p.contains("REAL")) return "Real Estate & Housing";
        return "Diversified Commercial";
    }

    private double toDouble(Object val, double fallback) {
        if (val instanceof Number n) return n.doubleValue();
        try {
            return val != null ? Double.parseDouble(val.toString()) : fallback;
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }

    private double round2(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).doubleValue();
    }
}
