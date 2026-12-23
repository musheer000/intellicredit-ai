package com.intellicredit.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

/**
 * Structured Credit Evaluation & Strict Input Validation Engine:
 * - Validates borrower, loan, bureau (score 300-900, strict YYYY-MM-DD, no future/impossible dates),
 *   bank statement (non-zero net cash flow), GST (active GSTIN), and consent expiry.
 * - Flags stale bureau reports (>180 days) and cancelled GST registrations.
 * - Computes EMI, +200bps Stressed EMI, DTI %, Stressed DTI %, Bank-to-GST %, and APPROVE/REVIEW/DECLINE.
 */
@Service
public class StructuredCreditEvaluationService {

    private static final DateTimeFormatter STRICT_ISO_DATE =
            DateTimeFormatter.ofPattern("uuuu-MM-dd").withResolverStyle(ResolverStyle.STRICT);

    public record EvaluationResult(
            String applicationId,
            String action, // ACCEPTED, FLAG, REJECT
            String decision, // APPROVE, REVIEW, DECLINE, REJECT
            String invalidField,
            List<String> flags,
            List<String> reasons,
            long emiInr,
            double dtiPct,
            long stressedEmiInr,
            double stressedDtiPct,
            double bankCreditsToGstTurnoverPct
    ) {}

    @SuppressWarnings("unchecked")
    public EvaluationResult evaluate(Map<String, Object> payload, LocalDate referenceDate) {
        LocalDate asOf = referenceDate != null ? referenceDate : LocalDate.now();
        String appId = payload.get("applicationId") != null ? String.valueOf(payload.get("applicationId")) : "UNKNOWN";

        // 1. Borrower Name
        Object borrowerObj = payload.get("borrowerName");
        if (borrowerObj == null || String.valueOf(borrowerObj).trim().isEmpty()) {
            return reject(appId, "borrowerName", "Borrower name is required.");
        }

        // 2. Loan Validation
        Map<String, Object> loan = asMap(payload.get("loan"));
        if (loan == null) return reject(appId, "loan", "Loan object is required.");

        Double amountInr = parseStrictNumber(loan.get("amountInr"));
        if (amountInr == null || amountInr <= 0) {
            return reject(appId, "loan.amountInr", "Loan amount must be a positive number.");
        }
        Double tenureD = parseStrictNumber(loan.get("tenureMonths"));
        if (tenureD == null || tenureD <= 0 || tenureD > 480) {
            return reject(appId, "loan.tenureMonths", "Loan tenure must be between 1 and 480 months.");
        }
        int tenureMonths = tenureD.intValue();
        Double annualRatePct = parseStrictNumber(loan.get("annualRatePct"));
        if (annualRatePct == null || annualRatePct <= 0 || annualRatePct > 60) {
            return reject(appId, "loan.annualRatePct", "Annual interest rate must be a valid positive number.");
        }

        // 3. Bureau Validation
        Map<String, Object> bureau = asMap(payload.get("bureau"));
        if (bureau == null) return reject(appId, "bureau", "Bureau object is required.");

        Double scoreD = parseStrictNumber(bureau.get("score"));
        if (scoreD == null || scoreD < 300 || scoreD > 900) {
            return reject(appId, "bureau.score", "Credit score must be between 300 and 900.");
        }
        int score = scoreD.intValue();

        Double overdueD = parseStrictNumber(bureau.get("overdueAmountInr"));
        if (overdueD == null || overdueD < 0) {
            return reject(appId, "bureau.overdueAmountInr", "Overdue amount cannot be negative.");
        }
        Double enquiriesD = parseStrictNumber(bureau.get("enquiriesLast6Months"));
        int enquiries = enquiriesD != null ? enquiriesD.intValue() : 0;

        List<String> flags = new ArrayList<>();
        if (bureau.get("reportDate") != null) {
            String reportDateStr = String.valueOf(bureau.get("reportDate")).trim();
            LocalDate reportDate;
            try {
                reportDate = LocalDate.parse(reportDateStr, STRICT_ISO_DATE);
            } catch (DateTimeParseException ex) {
                return reject(appId, "bureau.reportDate", "Invalid bureau report date (expected strict YYYY-MM-DD): " + reportDateStr);
            }
            if (reportDate.isAfter(asOf)) {
                return reject(appId, "bureau.reportDate", "Bureau report date cannot be in the future.");
            }
            long ageDays = ChronoUnit.DAYS.between(reportDate, asOf);
            if (ageDays > 180) {
                flags.add("Stale bureau report (" + ageDays + " days old) — refresh required.");
            }
        }

        // 4. Bank Statement Validation
        Map<String, Object> bank = asMap(payload.get("bankStatement"));
        if (bank == null) return reject(appId, "bankStatement", "Bank statement object is required.");

        Double netCashFlow = parseStrictNumber(bank.get("monthlyNetCashFlowInr"));
        if (netCashFlow == null || netCashFlow <= 0) {
            return reject(appId, "bankStatement.monthlyNetCashFlowInr", "Monthly net cash flow must be greater than zero.");
        }
        Double existingEmi = parseStrictNumber(bank.get("existingMonthlyEmiInr"));
        if (existingEmi == null || existingEmi < 0) {
            return reject(appId, "bankStatement.existingMonthlyEmiInr", "Existing monthly EMI cannot be negative.");
        }
        Double totalCredits = parseStrictNumber(bank.get("totalCreditsInr"));
        if (totalCredits == null || totalCredits < 0) {
            return reject(appId, "bankStatement.totalCreditsInr", "Total bank credits cannot be negative.");
        }
        Double bouncedD = parseStrictNumber(bank.get("bouncedPayments"));
        int bounced = bouncedD != null ? bouncedD.intValue() : 0;

        // 5. GST Validation
        Map<String, Object> gst = asMap(payload.get("gst"));
        if (gst == null) return reject(appId, "gst", "GST object is required.");

        Object gstinObj = gst.get("gstin");
        if (gstinObj == null || String.valueOf(gstinObj).trim().isEmpty()) {
            return reject(appId, "gst.gstin", "GSTIN is required.");
        }
        String gstStatus = gst.get("status") != null ? String.valueOf(gst.get("status")).trim().toUpperCase() : "ACTIVE";
        if ("CANCELLED".equals(gstStatus) || "SUSPENDED".equals(gstStatus)) {
            flags.add("GST registration status is " + gstStatus + " — manual compliance check required.");
        }
        Double gstTurnover = parseStrictNumber(gst.get("turnover12MonthsInr"));
        if (gstTurnover == null || gstTurnover <= 0) {
            return reject(appId, "gst.turnover12MonthsInr", "GST 12-month turnover must be positive.");
        }
        boolean returnsOnTime = Boolean.TRUE.equals(gst.get("returnsFiledOnTime"));

        // 6. Consent Validation (if present)
        Map<String, Object> consent = asMap(payload.get("consent"));
        if (consent != null && consent.get("expiresOn") != null) {
            String expStr = String.valueOf(consent.get("expiresOn")).trim();
            LocalDate expDate;
            try {
                expDate = LocalDate.parse(expStr, STRICT_ISO_DATE);
            } catch (DateTimeParseException ex) {
                return reject(appId, "consent.expiresOn", "Invalid consent expiry date (expected YYYY-MM-DD): " + expStr);
            }
            if (expDate.isBefore(asOf)) {
                return reject(appId, "consent.expiresOn", "Borrower consent expired on " + expStr + ".");
            }
        }

        // 7. Financial & DTI Calculations
        double dtiCeiling = payload.get("dtiCeilingPct") instanceof Number n ? n.doubleValue() : 43.0;
        double emi = computeEmi(amountInr, annualRatePct, tenureMonths);
        double stressedEmi = computeEmi(amountInr, annualRatePct + 2.0, tenureMonths);

        double dtiPct = round1(((existingEmi + emi) / netCashFlow) * 100.0);
        double stressedDtiPct = round1(((existingEmi + stressedEmi) / netCashFlow) * 100.0);
        double bankToGstPct = round1((totalCredits / gstTurnover) * 100.0);

        List<String> reasons = new ArrayList<>();
        String decision;
        if (stressedDtiPct > dtiCeiling || overdueD > 0 || score < 650 || bounced >= 4) {
            decision = "DECLINE";
            if (stressedDtiPct > dtiCeiling) reasons.add("Stressed DTI (" + stressedDtiPct + "%) exceeds " + dtiCeiling + "% ceiling.");
            if (overdueD > 0) reasons.add("Active bureau overdue amount of INR " + Math.round(overdueD) + ".");
            if (bounced >= 4) reasons.add("Repeated bounced payments (" + bounced + ").");
            if (score < 650) reasons.add("Bureau score (" + score + ") below minimum 650 threshold.");
        } else if (!flags.isEmpty() || score < 700 || bounced > 0 || !returnsOnTime || stressedDtiPct >= (dtiCeiling - 1.0) || enquiries >= 3 || bankToGstPct < 85.0) {
            decision = "REVIEW";
            if (stressedDtiPct >= (dtiCeiling - 1.0)) reasons.add("Stressed DTI (" + stressedDtiPct + "%) near " + dtiCeiling + "% ceiling.");
            if (bounced > 0) reasons.add(bounced + " bounced payment(s) in bank statement.");
            if (!returnsOnTime) reasons.add("Late GST return filing.");
            if (bankToGstPct < 85.0) reasons.add("Bank credits to GST turnover ratio (" + bankToGstPct + "%) below 85%.");
            if (score < 700) reasons.add("Moderate bureau score (" + score + ").");
            reasons.addAll(flags);
        } else {
            decision = "APPROVE";
            reasons.add("Good score (" + score + "), clean banking, stressed DTI (" + stressedDtiPct + "%) within " + dtiCeiling + "%.");
        }

        String action = flags.isEmpty() ? "ACCEPTED" : "FLAG";
        return new EvaluationResult(
                appId,
                action,
                decision,
                null,
                flags,
                reasons,
                Math.round(emi),
                dtiPct,
                Math.round(stressedEmi),
                stressedDtiPct,
                bankToGstPct
        );
    }

    private EvaluationResult reject(String appId, String invalidField, String reason) {
        return new EvaluationResult(appId, "REJECT", "REJECT", invalidField, List.of(), List.of(reason), 0L, 0.0, 0L, 0.0, 0.0);
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> asMap(Object obj) {
        return obj instanceof Map<?, ?> m ? (Map<String, Object>) m : null;
    }

    private Double parseStrictNumber(Object val) {
        if (val == null) return null;
        if (val instanceof Number n) {
            double d = n.doubleValue();
            return Double.isFinite(d) ? d : null;
        }
        return null;
    }

    private double computeEmi(double principal, double annualRatePct, int months) {
        double r = (annualRatePct / 100.0) / 12.0;
        double factor = Math.pow(1.0 + r, months);
        return (principal * r * factor) / Math.max(1e-9, factor - 1.0);
    }

    private double round1(double v) {
        return BigDecimal.valueOf(v).setScale(1, RoundingMode.HALF_UP).doubleValue();
    }
}
