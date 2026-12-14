package com.intellicredit.service;

import com.intellicredit.dto.LoanDtos.LoanResponse;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;

/**
 * Indian Banking & RBI Regulatory Standards Engine:
 * - PAN format & Aadhaar Verhoeff checksum validation
 * - CIBIL score band classification (300-900)
 * - RBI FOIR (Fixed Obligation to Income Ratio <= 50%) check
 * - RBI Priority Sector Lending (PSL) classification
 * - RBI Digital Lending Key Fact Statement (KFS) & 18% GST fee breakdown
 */
@Service
public class IndianBankingComplianceService {

    private static final Pattern PAN_PATTERN = Pattern.compile("^[A-Z]{5}[0-9]{4}[A-Z]$");
    private static final double USD_TO_INR = 84.0;

    private static final int[][] VERHOEFF_D = {
            {0, 1, 2, 3, 4, 5, 6, 7, 8, 9},
            {1, 2, 3, 4, 0, 6, 7, 8, 9, 5},
            {2, 3, 4, 0, 1, 7, 8, 9, 5, 6},
            {3, 4, 0, 1, 2, 8, 9, 5, 6, 7},
            {4, 0, 1, 2, 3, 9, 5, 6, 7, 8},
            {5, 9, 8, 7, 6, 0, 4, 3, 2, 1},
            {6, 5, 9, 8, 7, 1, 0, 4, 3, 2},
            {7, 6, 5, 9, 8, 2, 1, 0, 4, 3},
            {8, 7, 6, 5, 9, 3, 2, 1, 0, 4},
            {9, 8, 7, 6, 5, 4, 3, 2, 1, 0}
    };

    private static final int[][] VERHOEFF_P = {
            {0, 1, 2, 3, 4, 5, 6, 7, 8, 9},
            {1, 5, 7, 6, 2, 8, 3, 0, 9, 4},
            {5, 8, 0, 3, 7, 9, 6, 1, 4, 2},
            {8, 9, 1, 6, 0, 4, 3, 5, 2, 7},
            {9, 4, 5, 3, 1, 2, 6, 8, 7, 0},
            {4, 2, 8, 6, 5, 7, 3, 9, 0, 1},
            {2, 7, 9, 3, 8, 0, 6, 4, 1, 5},
            {7, 0, 4, 6, 9, 1, 3, 2, 5, 8}
    };

    public record KycCheckResult(
            boolean panValid,
            boolean aadhaarValid,
            String maskedPan,
            String maskedAadhaar,
            String ckycStatus
    ) {}

    public record RbiKfsReport(
            String regulatoryFramework,
            String cibilBand,
            double foirPercent,
            boolean foirCompliant,
            String pslCategory,
            boolean pslEligible,
            BigDecimal principalInr,
            BigDecimal monthlyEmiInr,
            BigDecimal processingFeeInr,
            BigDecimal gstOnFeeInr,
            BigDecimal netDisbursalInr,
            BigDecimal totalInterestInr,
            double effectiveAprPercent,
            int coolingOffDays,
            String nodalGrievanceOfficer,
            List<String> complianceChecklist
    ) {}

    public KycCheckResult validateIndianKyc(String pan, String aadhaar) {
        String cleanPan = pan == null ? "" : pan.trim().toUpperCase();
        String cleanAadhaar = aadhaar == null ? "" : aadhaar.replaceAll("[\\s-]", "");

        boolean panOk = PAN_PATTERN.matcher(cleanPan).matches();
        boolean aadhaarOk = isValidVerhoeffAadhaar(cleanAadhaar);

        String maskedPan = panOk ? cleanPan.substring(0, 2) + "XXXX" + cleanPan.substring(6) : "INVALID_PAN";
        String maskedAadhaar = aadhaarOk ? "XXXX-XXXX-" + cleanAadhaar.substring(8) : "INVALID_AADHAAR";
        String ckycStatus = (panOk && aadhaarOk) ? "CKYC_VERIFIED_EKYC_READY" : "MANUAL_KYC_REQUIRED";

        return new KycCheckResult(panOk, aadhaarOk, maskedPan, maskedAadhaar, ckycStatus);
    }

    public boolean isValidVerhoeffAadhaar(String digits) {
        if (digits == null || !digits.matches("^[2-9][0-9]{11}$")) {
            return false;
        }
        int c = 0;
        for (int i = 0; i < digits.length(); i++) {
            int digit = digits.charAt(digits.length() - 1 - i) - '0';
            c = VERHOEFF_D[c][VERHOEFF_P[i % 8][digit]];
        }
        return c == 0;
    }

    public RbiKfsReport buildKfsReport(LoanResponse loan) {
        double amountUsd = loan.requestedAmount().doubleValue();
        int months = Math.max(loan.termMonths(), 1);
        double apr = loan.recommendedApr() != null ? loan.recommendedApr().doubleValue() : 10.5;
        double foir = loan.estimatedDtiPercent() != null ? loan.estimatedDtiPercent().doubleValue() : 25.0;

        BigDecimal principalInr = BigDecimal.valueOf(amountUsd * USD_TO_INR).setScale(2, RoundingMode.HALF_UP);
        double monthlyRate = (apr / 100.0) / 12.0;
        double factor = Math.pow(1.0 + monthlyRate, months);
        double emiInrVal = (principalInr.doubleValue() * monthlyRate * factor) / Math.max(1e-9, factor - 1.0);
        BigDecimal emiInr = BigDecimal.valueOf(emiInrVal).setScale(2, RoundingMode.HALF_UP);
        BigDecimal totalPayableInr = emiInr.multiply(BigDecimal.valueOf(months));
        BigDecimal totalInterestInr = totalPayableInr.subtract(principalInr).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);

        BigDecimal processingFeeInr = principalInr.multiply(new BigDecimal("0.01")).setScale(2, RoundingMode.HALF_UP);
        BigDecimal gstOnFeeInr = processingFeeInr.multiply(new BigDecimal("0.18")).setScale(2, RoundingMode.HALF_UP);
        BigDecimal netDisbursalInr = principalInr.subtract(processingFeeInr).subtract(gstOnFeeInr).setScale(2, RoundingMode.HALF_UP);

        String pslCategory = classifyPsl(loan.loanPurpose(), principalInr);
        boolean pslEligible = !"NON_PSL_STANDARD".equals(pslCategory);
        boolean foirCompliant = foir <= 50.0;

        return new RbiKfsReport(
                "RBI Digital Lending Guidelines & Fair Practices Code (KFS)",
                classifyCibilBand(loan.creditScore() != null ? loan.creditScore() : 700),
                foir,
                foirCompliant,
                pslCategory,
                pslEligible,
                principalInr,
                emiInr,
                processingFeeInr,
                gstOnFeeInr,
                netDisbursalInr,
                totalInterestInr,
                apr,
                3,
                "nodal.grievance@intellicredit.in (RBI Integrated Ombudsman Scheme)",
                List.of(
                        foirCompliant ? "PASS: FOIR <= 50% RBI prudent limit" : "FLAG: FOIR exceeds 50% limit",
                        pslEligible ? "TAGGED: Eligible under RBI Priority Sector Lending (" + pslCategory + ")" : "STANDARD: Non-PSL Commercial/Retail",
                        "DISCLOSED: 1.00% Processing Fee + 18% GST & 3-Day Cooling-Off Period per RBI KFS"
                )
        );
    }

    public Map<String, Object> buildRbiPreview(
            BigDecimal amountUsd,
            int termMonths,
            String purpose,
            int creditScore,
            double foirPercent,
            double aprPercent,
            String pan,
            String aadhaar) {
        LoanResponse synthetic = new LoanResponse(
                0L, 0L, "", "", null, null,
                amountUsd, termMonths, purpose,
                BigDecimal.ZERO, creditScore, 0, "A",
                BigDecimal.valueOf(foirPercent), BigDecimal.valueOf(aprPercent),
                null, 0, "CLEAR", "NONE", null, null, null, null, null, null
        );
        return Map.of(
                "kfs", buildKfsReport(synthetic),
                "kyc", validateIndianKyc(pan, aadhaar)
        );
    }

    private String classifyCibilBand(int score) {
        if (score >= 750) return "CIBIL Prime (750-900)";
        if (score >= 700) return "CIBIL Near-Prime (700-749)";
        if (score >= 650) return "CIBIL Standard (650-699)";
        return "CIBIL Sub-Prime (<650)";
    }

    private String classifyPsl(String purpose, BigDecimal principalInr) {
        String p = purpose == null ? "" : purpose.toUpperCase();
        if (p.contains("AGRI") || p.contains("FARM") || p.contains("CROP")) return "PSL_AGRICULTURE";
        if (p.contains("SME") || p.contains("MSME") || p.contains("EQUIPMENT") || p.contains("BUSINESS")) return "PSL_MSME";
        if (p.contains("EDU") || p.contains("TUITION") || p.contains("STUDENT")) return "PSL_EDUCATION";
        if ((p.contains("HOME") || p.contains("HOUSING")) && principalInr.compareTo(new BigDecimal("3500000")) <= 0) {
            return "PSL_AFFORDABLE_HOUSING";
        }
        return "NON_PSL_STANDARD";
    }
}
