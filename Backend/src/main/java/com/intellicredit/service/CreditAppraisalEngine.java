package com.intellicredit.service;

import com.intellicredit.dto.LoanDtos.LoanResponse;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

/**
 * Loan Officer Credit Appraisal & Spreading Engine:
 * - DSCR, ICR, TOL/TNW & Working Capital ratio calculation
 * - Quality of Earnings: GST vs Bank Credits vs ITR revenue reconciliation
 * - Collateral haircut valuation, LTV % & CERSAI/ROC security perfection check
 * - Early Warning & IRAC / SMA classification (STANDARD, SMA-0, SMA-1, SMA-2)
 * - Structured, editable Credit Memo generation with human-in-the-loop sign-off
 */
@Service
public class CreditAppraisalEngine {

    public record AppraisalRequest(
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
            String deviationNotes,
            String covenantNotes
    ) {}

    public record AppraisalReport(
            Long loanId,
            double dscr,
            double icr,
            double tolToTnw,
            double gstBankVariancePct,
            String earningsQualityVerdict,
            double haircutAppliedPct,
            double eligibleCollateralUsd,
            double ltvPercent,
            String securityPerfectionStatus,
            String earlyWarningStatus,
            String internalRating,
            List<String> redFlags,
            List<String> preDisbursementConditions,
            String creditMemoDraft,
            String humanReviewStatement,
            String generatedAt
    ) {}

    public AppraisalReport evaluate(LoanResponse loan, AppraisalRequest req) {
        double amount = loan.requestedAmount().doubleValue();
        double annualDebt = Math.max(req.annualDebtServiceUsd(), Math.max(1.0, (amount / Math.max(loan.termMonths(), 1)) * 12.0));
        double dscr = round2(req.ebitdaUsd() / annualDebt);
        double icr = round2(req.ebitdaUsd() / Math.max(req.annualInterestExpenseUsd(), 1.0));
        double tolToTnw = round2(req.totalOutsideLiabilitiesUsd() / Math.max(req.tangibleNetWorthUsd(), 1.0));

        // Quality of Earnings: GST vs Bank Credits vs ITR reconciliation
        double maxRev = Math.max(req.gstTurnoverUsd(), Math.max(req.bankCreditsUsd(), Math.max(req.itrIncomeUsd(), 1.0)));
        double minRev = Math.min(req.gstTurnoverUsd(), Math.min(req.bankCreditsUsd(), req.itrIncomeUsd()));
        double variancePct = round2(((maxRev - minRev) / maxRev) * 100.0);

        String earningsVerdict = variancePct <= 10.0
                ? "RECONCILED_CLEAN"
                : (variancePct <= 20.0 ? "MINOR_VARIANCE_EXPLAINABLE" : "MISMATCH_CIRCULAR_TRADING_ALERT");

        // Collateral Haircut & LTV
        String colType = req.collateralType() == null ? "NONE" : req.collateralType().trim().toUpperCase();
        double haircutPct = switch (colType) {
            case "LIQUID_FD", "FD" -> 10.0;
            case "RESIDENTIAL_PROPERTY", "COMMERCIAL_PROPERTY", "PROPERTY" -> 25.0;
            case "MACHINERY", "EQUIPMENT" -> 35.0;
            case "INVENTORY_RECEIVABLES" -> 50.0;
            default -> 100.0;
        };
        double eligibleCollateral = round2(req.collateralMarketValueUsd() * (1.0 - haircutPct / 100.0));
        double ltvPercent = eligibleCollateral > 0 ? round2((amount / eligibleCollateral) * 100.0) : 100.0;

        String securityStatus = ("NONE".equals(colType) || req.collateralMarketValueUsd() <= 0)
                ? "UNSECURED_CASHFLOW_BASED"
                : (req.cersaiRegistered() && req.titleClear()
                        ? "PERFECTED_CERSAI_TITLE_CLEAR"
                        : "PENDING_SECURITY_PERFECTION");

        // Early Warning & IRAC SMA Classification
        String earlyWarning;
        if (req.overdueDays() > 90) {
            earlyWarning = "NPA_SUBSTANDARD_WATCH";
        } else if (req.overdueDays() > 60) {
            earlyWarning = "SMA-2 (61-90 DPD)";
        } else if (req.overdueDays() > 30) {
            earlyWarning = "SMA-1 (31-60 DPD)";
        } else if (req.overdueDays() > 0) {
            earlyWarning = "SMA-0 (1-30 DPD)";
        } else {
            earlyWarning = "STANDARD_PERFORMING";
        }

        List<String> redFlags = new ArrayList<>();
        if (dscr < 1.25) redFlags.add("Low DSCR (" + dscr + "x < 1.25x benchmark)");
        if (icr < 1.5) redFlags.add("Tight Interest Coverage (" + icr + "x < 1.50x)");
        if (tolToTnw > 3.0) redFlags.add("Elevated Leverage (TOL/TNW " + tolToTnw + "x > 3.0x)");
        if (variancePct > 15.0) redFlags.add("GST / Bank / ITR revenue mismatch of " + variancePct + "%");
        if (req.overdueDays() > 0) redFlags.add("Early Warning DPD status: " + earlyWarning);
        if (redFlags.isEmpty()) redFlags.add("None — cash flows, leverage & GST-bank reconciliation pass policy norms.");

        List<String> conditions = new ArrayList<>();
        conditions.add("Signed RBI Key Fact Statement (KFS) & 3-day cooling-off acknowledgment");
        if (!"UNSECURED_CASHFLOW_BASED".equals(securityStatus) && !"PERFECTED_CERSAI_TITLE_CLEAR".equals(securityStatus)) {
            conditions.add("Complete CERSAI / ROC charge registration & legal title opinion prior to disbursal");
        }
        if (req.covenantNotes() != null && !req.covenantNotes().isBlank()) {
            conditions.add("Covenant: " + req.covenantNotes().trim());
        } else {
            conditions.add("Maintain minimum DSCR >= 1.25x and submit quarterly GST-3B returns");
        }

        String internalRating = (dscr >= 1.5 && variancePct <= 10.0 && req.overdueDays() == 0)
                ? "IC-1 (PRIME)"
                : (dscr >= 1.2 && variancePct <= 20.0 ? "IC-2 (MODERATE)" : "IC-3 (HIGH_SCRUTINY)");

        String memo = buildCreditMemo(loan, dscr, icr, tolToTnw, variancePct, earningsVerdict,
                colType, eligibleCollateral, ltvPercent, securityStatus, earlyWarning, internalRating, req, redFlags);

        return new AppraisalReport(
                loan.id(),
                dscr,
                icr,
                tolToTnw,
                variancePct,
                earningsVerdict,
                haircutPct,
                eligibleCollateral,
                ltvPercent,
                securityStatus,
                earlyWarning,
                internalRating,
                redFlags,
                conditions,
                memo,
                "Human-in-the-Loop Guarantee: AI structures spreading, ratios, and memo drafts; final credit sanction requires human Loan Officer recommendation and Underwriter sign-off.",
                Instant.now().toString()
        );
    }

    public AppraisalReport buildSamplePublicMemo() {
        LoanResponse sampleLoan = new LoanResponse(
                1042L, 1L, "Aarav Precision Components Pvt Ltd", "borrower@example.com",
                2L, "Priya Nair (Loan Officer)",
                new BigDecimal("45000.00"), 36, "SME Equipment Expansion",
                new BigDecimal("125000.00"), 765, 89, "AAA",
                new BigDecimal("13.24"), new BigDecimal("6.25"), "APPROVE",
                8, "CLEAR", "NONE", null, null, null, null, null, null
        );
        AppraisalRequest sampleReq = new AppraisalRequest(
                78000.0, 22000.0, 4200.0, 95000.0, 82000.0,
                420000.0, 412000.0, 415000.0,
                "MACHINERY", 75000.0, true, true, 0,
                "None — within POL-CR-101 & POL-DTI-204",
                "Maintain DSCR >= 1.25x & quarterly GST-3B filing"
        );
        return evaluate(sampleLoan, sampleReq);
    }

    public Map<String, Object> defaultRequestFromLoan(LoanResponse loan) {
        double amount = loan.requestedAmount().doubleValue();
        double income = loan.annualIncome().doubleValue();
        double estDebt = Math.max(1.0, (amount / Math.max(loan.termMonths(), 1)) * 12.0);
        return Map.of(
                "ebitdaUsd", round2(income * 0.62),
                "annualDebtServiceUsd", round2(estDebt),
                "annualInterestExpenseUsd", round2(amount * 0.085),
                "totalOutsideLiabilitiesUsd", round2(amount * 1.4),
                "tangibleNetWorthUsd", round2(income * 0.85),
                "gstTurnoverUsd", round2(income * 2.4),
                "bankCreditsUsd", round2(income * 2.34),
                "itrIncomeUsd", round2(income * 2.38)
        );
    }

    private String buildCreditMemo(
            LoanResponse loan,
            double dscr,
            double icr,
            double tolToTnw,
            double variancePct,
            String earningsVerdict,
            String colType,
            double eligibleCollateral,
            double ltvPercent,
            String securityStatus,
            String earlyWarning,
            String internalRating,
            AppraisalRequest req,
            List<String> redFlags) {
        String deviations = (req.deviationNotes() == null || req.deviationNotes().isBlank())
                ? "Nil policy deviations."
                : req.deviationNotes().trim();
        return """
                CREDIT APPRAISAL MEMORANDUM (CAM) — REF #%d
                Borrower: %s | Facility: %s | Requested: $%,.2f (%d months)
                Internal Rating: %s | Bureau Score: %d | Early Warning: %s

                1. FINANCIAL SPREADING & DEBT SERVICE RATIOS
                • DSCR: %.2fx (Benchmark >= 1.25x) | ICR: %.2fx | Leverage (TOL/TNW): %.2fx
                • Quality of Earnings (GST vs Bank vs ITR Variance): %.2f%% (%s)

                2. SECURITY, COLLATERAL & PERFECTION
                • Collateral: %s | Eligible Value (post-haircut): $%,.2f | LTV: %.2f%%
                • Charge & Title Status: %s

                3. RISK SIGNALS & POLICY DEVIATIONS
                • Signals: %s
                • Deviations: %s

                4. LOAN OFFICER RECOMMENDATION & HUMAN SIGN-OFF
                • Recommended Pricing: %.2f%% APR | Prepared for Sanctioning Committee / Underwriter review.
                """.formatted(
                loan.id(),
                loan.applicantName(),
                loan.loanPurpose(),
                loan.requestedAmount().doubleValue(),
                loan.termMonths(),
                internalRating,
                loan.creditScore() != null ? loan.creditScore() : 700,
                earlyWarning,
                dscr,
                icr,
                tolToTnw,
                variancePct,
                earningsVerdict,
                colType,
                eligibleCollateral,
                ltvPercent,
                securityStatus,
                String.join("; ", redFlags),
                deviations,
                loan.recommendedApr() != null ? loan.recommendedApr().doubleValue() : 9.5
        );
    }

    private double round2(double v) {
        if (!Double.isFinite(v)) return 0.0;
        return BigDecimal.valueOf(v).setScale(2, RoundingMode.HALF_UP).doubleValue();
    }
}
