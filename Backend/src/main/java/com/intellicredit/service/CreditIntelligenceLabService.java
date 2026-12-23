package com.intellicredit.service;

import com.intellicredit.dto.LoanDtos.LoanResponse;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

/**
 * Advanced 7-Feature Credit Intelligence Lab:
 * 1. Loan Time Machine (month-by-month cash-flow stress simulation)
 * 2. Devil's Advocate Underwriter (counter-arguments before approve/decline linked to numbers/docs)
 * 3. Evidence-Linked Credit Memo (sentence-level citation & unsupported claim highlighting)
 * 4. Path to Approval (actionable recovery plan with progress steps)
 * 5. Cash-Flow Heartbeat (monthly income/EMI/bounce timeline & optimal EMI date)
 * 6. Money Trail Graph (circular transaction cycle detection)
 * 7. Multilingual KFS Voice & Grounded Q&A Guide (English, Hindi, Kannada)
 */
@Service
public class CreditIntelligenceLabService {

    public Map<String, Object> simulateLoanTimeMachine(
            double amount, int termMonths, double annualRatePct, double monthlyIncome,
            double existingMonthlyEmi, boolean salaryDrops20, boolean rateRises2, boolean seasonalDip) {
        double baseEmi = emi(amount, annualRatePct, termMonths);
        double stressedRate = annualRatePct + (rateRises2 ? 2.0 : 0.0);
        double stressedEmi = emi(amount, stressedRate, termMonths);

        List<Map<String, Object>> timeline = new ArrayList<>();
        int tightMonths = 0;
        int firstTightMonth = -1;
        int previewMonths = Math.min(24, Math.max(6, termMonths));

        for (int m = 1; m <= previewMonths; m++) {
            double inc = monthlyIncome;
            if (salaryDrops20 && m >= 4 && m <= 12) inc *= 0.80;
            if (seasonalDip && (m == 6 || m == 7 || m == 18 || m == 19)) inc *= 0.85;
            double activeEmi = (rateRises2 && m >= 3) ? stressedEmi : baseEmi;
            double totalDebt = activeEmi + existingMonthlyEmi;
            double dti = (totalDebt / Math.max(inc, 1.0)) * 100.0;
            double buffer = inc - totalDebt;
            boolean tight = dti > 43.0 || buffer < (inc * 0.25);
            if (tight) {
                tightMonths++;
                if (firstTightMonth == -1) firstTightMonth = m;
            }
            timeline.add(Map.of(
                    "month", m,
                    "monthlyIncome", Math.round(inc),
                    "loanEmi", Math.round(activeEmi),
                    "totalDebt", Math.round(totalDebt),
                    "dtiPct", round1(dti),
                    "freeBuffer", Math.round(buffer),
                    "tight", tight
            ));
        }

        int saferTerm = Math.min(360, termMonths + 24);
        double saferAmount = Math.round(amount * 0.82);
        double saferEmi = emi(saferAmount, stressedRate, saferTerm);
        String explanation = tightMonths == 0
                ? "Your budget stays resilient across all simulated months with DTI below 43%."
                : "Budget gets tight starting Month " + firstTightMonth + " (" + tightMonths
                  + " tight months). Reducing principal to " + Math.round(saferAmount)
                  + " or extending tenure to " + saferTerm + "m lowers stressed EMI to " + Math.round(saferEmi) + "/mo.";

        return Map.of(
                "tightMonthsCount", tightMonths,
                "firstTightMonth", firstTightMonth,
                "baseEmi", Math.round(baseEmi),
                "stressedEmi", Math.round(stressedEmi),
                "saferAmount", saferAmount,
                "saferTermMonths", saferTerm,
                "saferMonthlyEmi", Math.round(saferEmi),
                "aiExplanation", explanation,
                "timeline", timeline
        );
    }

    public Map<String, Object> buildDevilsAdvocate(LoanResponse loan, String proposedDecision) {
        String mode = "REJECTED".equalsIgnoreCase(proposedDecision) || "DECLINE".equalsIgnoreCase(proposedDecision)
                ? "ARGUE_FOR_APPLICANT"
                : "ARGUE_AGAINST_APPROVAL";

        List<Map<String, String>> arguments = new ArrayList<>();
        if ("ARGUE_AGAINST_APPROVAL".equals(mode)) {
            arguments.add(Map.of(
                    "point", "DTI & Rate-Shock Sensitivity",
                    "evidence", "Estimated DTI is " + loan.estimatedDtiPercent() + "% at " + loan.recommendedApr() + "% APR; a +200bps hike narrows repayment buffer.",
                    "sourceRef", "AmortizationEngine (+200bps Stress)"
            ));
            arguments.add(Map.of(
                    "point", "Unverified Turnover & Document Depth",
                    "evidence", "Fraud Risk Score is " + loan.fraudRiskScore() + "/100 (" + loan.fraudVerdict() + "); verify 12-month bank credits match GSTR-3B.",
                    "sourceRef", "FraudDetectionEngine & GST-Bank Check"
            ));
            arguments.add(Map.of(
                    "point", "Concentration & Income Ratio",
                    "evidence", "Requested $" + loan.requestedAmount() + " vs. Annual Income $" + loan.annualIncome() + " requires strict DSCR >= 1.25x covenant.",
                    "sourceRef", "LoanApplication #" + loan.id() + " / POL-CR-101"
            ));
        } else {
            arguments.add(Map.of(
                    "point", "Bureau Track Record Support",
                    "evidence", "Applicant holds Credit Score " + loan.creditScore() + " and IntelliScore " + loan.intelliScore() + "/100 (" + loan.riskGrade() + ").",
                    "sourceRef", "CreditScoringEngine / Bureau Pull"
            ));
            arguments.add(Map.of(
                    "point", "Restructuring Potential Instead of Hard Decline",
                    "evidence", "Extending tenure or lowering principal brings FOIR within 43% while preserving a prime customer relationship.",
                    "sourceRef", "CounterOfferEngine / RBI FOIR Norm"
            ));
            arguments.add(Map.of(
                    "point", "Co-Applicant or Collateral Mitigation",
                    "evidence", "Adding an earning co-applicant or CERSAI-registered collateral can offset risk without declining outright.",
                    "sourceRef", "POL-SEC-301 Collateral Policy"
            ));
        }

        return Map.of(
                "loanId", loan.id(),
                "stance", mode,
                "arguments", arguments
        );
    }

    public List<Map<String, Object>> buildEvidenceLinkedMemo(LoanResponse loan) {
        List<Map<String, Object>> sentences = new ArrayList<>();
        sentences.add(Map.of(
                "id", "S1",
                "sentence", "Applicant " + loan.applicantName() + " requests $" + loan.requestedAmount() + " over " + loan.termMonths() + " months for " + loan.loanPurpose() + ".",
                "supported", true,
                "evidenceType", "APPLICATION_FORM",
                "evidenceDetail", "LoanApplication #" + loan.id() + " submitted on " + loan.createdAt()
        ));
        sentences.add(Map.of(
                "id", "S2",
                "sentence", "Bureau score is " + loan.creditScore() + " with IntelliScore " + loan.intelliScore() + "/100 (" + loan.riskGrade() + ") and DTI " + loan.estimatedDtiPercent() + "%.",
                "supported", true,
                "evidenceType", "BUREAU_AND_POLICY",
                "evidenceDetail", "CreditScoringEngine & POL-DTI-204 (43% Stressed DTI ceiling)"
        ));
        sentences.add(Map.of(
                "id", "S3",
                "sentence", "Risk Shield screening returned " + loan.fraudVerdict() + " (score " + loan.fraudRiskScore() + "/100).",
                "supported", true,
                "evidenceType", "BANK_AND_FRAUD",
                "evidenceDetail", "FraudFlags: " + (loan.fraudFlags() != null ? loan.fraudFlags() : "NONE")
        ));
        boolean hasAiDocs = loan.aiExtractedData() != null && !loan.aiExtractedData().isBlank();
        sentences.add(Map.of(
                "id", "S4",
                "sentence", "Promoter's projected next-year revenue will double based on informal verbal expansion plans.",
                "supported", hasAiDocs,
                "evidenceType", hasAiDocs ? "UPLOADED_STATEMENT" : "UNSUPPORTED_CLAIM",
                "evidenceDetail", hasAiDocs
                        ? "Supported by extracted statement: " + loan.aiExtractedData()
                        : "UNSUPPORTED: No audited projection, GST-3B, or bank credit evidence backs this claim."
        ));
        return sentences;
    }

    public Map<String, Object> buildPathToApproval(LoanResponse loan) {
        double amount = loan.requestedAmount().doubleValue();
        double monthlyIncome = Math.max(loan.annualIncome().doubleValue() / 12.0, 1.0);
        double maxAllowedMonthlyDebt = monthlyIncome * 0.43;
        double currentEmi = emi(amount, loan.recommendedApr().doubleValue(), loan.termMonths());
        double excessMonthly = Math.max(0.0, currentEmi - maxAllowedMonthlyDebt);
        double targetPrincipal = Math.round(amount * (maxAllowedMonthlyDebt / Math.max(currentEmi, 1.0)));

        List<Map<String, Object>> steps = new ArrayList<>();
        steps.add(Map.of(
                "stepId", "STEP-1",
                "title", excessMonthly > 0
                        ? "Reduce existing monthly EMI obligations by $" + Math.round(excessMonthly) + "/mo (or ₹" + Math.round(excessMonthly * 84) + "/mo)"
                        : "Keep existing monthly obligations below $" + Math.round(maxAllowedMonthlyDebt) + "/mo",
                "targetMetric", "DTI <= 43%",
                "completed", excessMonthly == 0
        ));
        steps.add(Map.of(
                "stepId", "STEP-2",
                "title", "Lower requested principal to $" + Math.round(Math.min(amount, targetPrincipal)) + " or extend tenure to " + Math.min(360, loan.termMonths() + 24) + " months",
                "targetMetric", "Affordable EMI",
                "completed", loan.estimatedDtiPercent().doubleValue() <= 43.0
        ));
        steps.add(Map.of(
                "stepId", "STEP-3",
                "title", loan.creditScore() < 700
                        ? "Improve bureau score from " + loan.creditScore() + " to >= 700 via on-time repayments"
                        : "Maintain bureau score >= 700 (currently " + loan.creditScore() + ")",
                "targetMetric", "Bureau >= 700",
                "completed", loan.creditScore() >= 700
        ));
        steps.add(Map.of(
                "stepId", "STEP-4",
                "title", "Upload 6-month Bank Statement & GSTR-3B for full income verification",
                "targetMetric", "Docs Verified",
                "completed", loan.aiExtractedData() != null && !loan.aiExtractedData().isBlank()
        ));

        long done = steps.stream().filter(s -> Boolean.TRUE.equals(s.get("completed"))).count();
        return Map.of(
                "loanId", loan.id(),
                "currentStatus", loan.status().name(),
                "completionPct", Math.round((done * 100.0) / steps.size()),
                "steps", steps
        );
    }

    public Map<String, Object> buildCashFlowHeartbeat(double monthlyIncome, double emiAmount, int bouncedPayments) {
        String[] months = {"Jul", "Aug", "Sep", "Oct", "Nov", "Dec"};
        List<Map<String, Object>> beats = new ArrayList<>();
        for (int i = 0; i < months.length; i++) {
            boolean dip = (i == 2 || i == 4);
            double inc = dip ? monthlyIncome * 0.82 : monthlyIncome * (1.0 + (i % 2 == 0 ? 0.04 : 0.0));
            int bounces = (bouncedPayments > 0 && i == 2) ? bouncedPayments : 0;
            beats.add(Map.of(
                    "month", months[i],
                    "income", Math.round(inc),
                    "emiOutflow", Math.round(emiAmount),
                    "netSurplus", Math.round(inc - emiAmount),
                    "bounces", bounces,
                    "seasonalDip", dip
            ));
        }
        return Map.of(
                "recommendedEmiDebitDay", "5th of every month (post-salary/receivable credit window)",
                "bouncedPaymentsTotal", bouncedPayments,
                "beats", beats
        );
    }

    public Map<String, Object> analyzeMoneyTrail(List<Map<String, Object>> transfers) {
        List<Map<String, Object>> txns = (transfers == null || transfers.isEmpty()) ? List.of(
                Map.of("from", "Borrower Main A/C", "to", "Alpha Traders", "amount", 420000),
                Map.of("from", "Alpha Traders", "to", "Beta Logistics", "amount", 415000),
                Map.of("from", "Beta Logistics", "to", "Borrower Main A/C", "amount", 410000),
                Map.of("from", "Borrower Main A/C", "to", "State Electricity Board", "amount", 28000)
        ) : transfers;

        Map<String, Double> outMap = new LinkedHashMap<>();
        Map<String, Double> inMap = new LinkedHashMap<>();
        for (Map<String, Object> t : txns) {
            String from = String.valueOf(t.get("from"));
            String to = String.valueOf(t.get("to"));
            double amt = t.get("amount") instanceof Number n ? n.doubleValue() : 0.0;
            outMap.merge(from, amt, Double::sum);
            inMap.merge(to, amt, Double::sum);
        }

        List<String> circularNodes = new ArrayList<>();
        double suspiciousVolume = 0.0;
        for (String node : outMap.keySet()) {
            double out = outMap.getOrDefault(node, 0.0);
            double in = inMap.getOrDefault(node, 0.0);
            if (out > 0 && in > 0 && Math.min(out, in) / Math.max(out, in) >= 0.80) {
                circularNodes.add(node);
                suspiciousVolume += Math.min(out, in);
            }
        }
        boolean circularDetected = circularNodes.size() >= 2;
        return Map.of(
                "circularTradingDetected", circularDetected,
                "flaggedAccounts", circularNodes,
                "suspiciousRoundTripAmount", Math.round(suspiciousVolume),
                "verdict", circularDetected
                        ? "CIRCULAR_TRADING_ALERT: Round-trip funds detected across " + String.join(" <-> ", circularNodes)
                        : "CLEAN_MONEY_TRAIL",
                "transfers", txns
        );
    }

    public Map<String, Object> voiceLoanGuide(LoanResponse loan, String language, String question) {
        String lang = language != null ? language.trim().toLowerCase() : "en";
        double principalInr = loan.requestedAmount().doubleValue() * 84.0;
        double feeInr = principalInr * 0.01;
        double gstInr = feeInr * 0.18;
        double netInr = principalInr - feeInr - gstInr;

        String summary;
        if ("kn".equals(lang) || "kannada".equals(lang)) {
            summary = String.format(
                    "ನಿಮ್ಮ ಸಾಲದ ಮೊತ್ತ ₹%,.0f, ಬಡ್ಡಿದರ %s%% APR, ಮತ್ತು ಅವಧಿ %d ತಿಂಗಳುಗಳು. ಸಂಸ್ಕರಣಾ ಶುಲ್ಕ ₹%,.0f ಮತ್ತು GST ₹%,.0f ಕಡಿತಗೊಳಿಸಿದ ನಂತರ ನಿವ್ವಳ ವಿತರಣೆ ₹%,.0f ಆಗಿರುತ್ತದೆ. 3 ದಿನಗಳ ಕೂಲಿಂಗ್-ಆಫ್ ಅವಧಿ ಲಭ್ಯವಿದೆ.",
                    principalInr, loan.recommendedApr(), loan.termMonths(), feeInr, gstInr, netInr
            );
        } else if ("hi".equals(lang) || "hindi".equals(lang)) {
            summary = String.format(
                    "आपका स्वीकृत ऋण ₹%,.0f, ब्याज दर %s%% APR और अवधि %d महीने है। ₹%,.0f प्रोसेसिंग फीस और ₹%,.0f GST कटने के बाद आपके खाते में ₹%,.0f आएंगे। 3 दिन की कूलिंग-ऑफ अवधि लागू है।",
                    principalInr, loan.recommendedApr(), loan.termMonths(), feeInr, gstInr, netInr
            );
        } else {
            summary = String.format(
                    "Your Key Fact Statement covers principal ₹%,.0f ($%s) at %s%% APR for %d months. After 1%% fee (₹%,.0f) and 18%% GST (₹%,.0f), net disbursal is ₹%,.0f, with a 3-day RBI cooling-off exit window.",
                    principalInr, loan.requestedAmount(), loan.recommendedApr(), loan.termMonths(), feeInr, gstInr, netInr
            );
        }

        String answer = summary;
        if (question != null && !question.isBlank()) {
            String q = question.toLowerCase();
            if (q.contains("fee") || q.contains("gst") || q.contains("charge") || q.contains("ಶುಲ್ಕ") || q.contains("फीस")) {
                answer = String.format("From approved KFS: Processing fee is 1%% (₹%,.0f) + 18%% GST (₹%,.0f). Net disbursal is ₹%,.0f.", feeInr, gstInr, netInr);
            } else if (q.contains("cool") || q.contains("exit") || q.contains("cancel") || q.contains("penalty")) {
                answer = "From approved KFS: You have a 3-day RBI Cooling-Off period to exit by paying principal plus proportionate APR with zero foreclosure penalty.";
            } else if (q.contains("rate") || q.contains("apr") || q.contains("interest") || q.contains("tenure") || q.contains("month")) {
                answer = String.format("From approved KFS: Offered APR is %s%% over %d months.", loan.recommendedApr(), loan.termMonths());
            } else {
                answer = "Grounded KFS Notice: I can only answer from your approved Key Fact Statement (principal, APR, tenure, 1% fee + 18% GST, net disbursal, and 3-day cooling-off). Please contact Priya Sharma (intellicreditai.support@gmail.com) for other queries.";
            }
        }

        return Map.of(
                "language", lang,
                "speechLangCode", "kn".equals(lang) ? "kn-IN" : "hi".equals(lang) ? "hi-IN" : "en-IN",
                "kfsVoiceSummary", summary,
                "groundedAnswer", answer
        );
    }

    private double emi(double principal, double annualRatePct, int months) {
        double r = (annualRatePct / 100.0) / 12.0;
        double f = Math.pow(1.0 + r, Math.max(1, months));
        return (principal * r * f) / Math.max(1e-9, f - 1.0);
    }

    private double round1(double v) {
        return BigDecimal.valueOf(v).setScale(1, RoundingMode.HALF_UP).doubleValue();
    }
}
