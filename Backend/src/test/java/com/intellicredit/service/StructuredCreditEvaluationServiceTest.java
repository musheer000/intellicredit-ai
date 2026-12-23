package com.intellicredit.service;

import static org.junit.jupiter.api.Assertions.*;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class StructuredCreditEvaluationServiceTest {

    private final StructuredCreditEvaluationService service = new StructuredCreditEvaluationService();
    private final LocalDate testDate = LocalDate.of(2026, 12, 23);

    private Map<String, Object> baseValidInput() {
        Map<String, Object> root = new HashMap<>();
        root.put("applicationId", "APP-001");
        root.put("borrowerName", "Sample Traders Pvt Ltd");
        root.put("dtiCeilingPct", 43);

        Map<String, Object> loan = new HashMap<>();
        loan.put("amountInr", 2500000);
        loan.put("tenureMonths", 60);
        loan.put("annualRatePct", 11.0);
        root.put("loan", loan);

        Map<String, Object> bureau = new HashMap<>();
        bureau.put("score", 752);
        bureau.put("activeLoans", 2);
        bureau.put("overdueAmountInr", 0);
        bureau.put("enquiriesLast6Months", 1);
        bureau.put("reportDate", "2026-12-20");
        root.put("bureau", bureau);

        Map<String, Object> bank = new HashMap<>();
        bank.put("months", 12);
        bank.put("totalCreditsInr", 11400000);
        bank.put("averageBalanceInr", 320000);
        bank.put("bouncedPayments", 0);
        bank.put("monthlyNetCashFlowInr", 180000);
        bank.put("existingMonthlyEmiInr", 18000);
        root.put("bankStatement", bank);

        Map<String, Object> gst = new HashMap<>();
        gst.put("gstin", "TEST-GSTIN-001");
        gst.put("status", "ACTIVE");
        gst.put("turnover12MonthsInr", 12000000);
        gst.put("returnsFiledOnTime", true);
        root.put("gst", gst);

        Map<String, Object> consent = new HashMap<>();
        consent.put("consentId", "TEST-CONSENT-001");
        consent.put("expiresOn", "2027-03-31");
        root.put("consent", consent);

        return root;
    }

    @Test
    void verifiesApp001ApproveApp002ReviewApp003Decline() {
        // APP-001: APPROVE
        var r1 = service.evaluate(baseValidInput(), testDate);
        assertEquals("ACCEPTED", r1.action());
        assertEquals("APPROVE", r1.decision());
        assertEquals(54356L, r1.emiInr());
        assertEquals(40.2, r1.dtiPct());
        assertEquals(56883L, r1.stressedEmiInr());
        assertEquals(41.6, r1.stressedDtiPct());
        assertEquals(95.0, r1.bankCreditsToGstTurnoverPct());

        // APP-002: REVIEW
        Map<String, Object> app2 = baseValidInput();
        app2.put("applicationId", "APP-002");
        ((Map<String, Object>) app2.get("bureau")).put("score", 688);
        ((Map<String, Object>) app2.get("bureau")).put("enquiriesLast6Months", 3);
        ((Map<String, Object>) app2.get("bankStatement")).put("totalCreditsInr", 8600000);
        ((Map<String, Object>) app2.get("bankStatement")).put("bouncedPayments", 2);
        ((Map<String, Object>) app2.get("bankStatement")).put("existingMonthlyEmiInr", 19500);
        ((Map<String, Object>) app2.get("gst")).put("turnover12MonthsInr", 10400000);
        ((Map<String, Object>) app2.get("gst")).put("returnsFiledOnTime", false);
        var r2 = service.evaluate(app2, testDate);
        assertEquals("REVIEW", r2.decision());
        assertEquals(41.0, r2.dtiPct());
        assertEquals(42.4, r2.stressedDtiPct());
        assertEquals(82.7, r2.bankCreditsToGstTurnoverPct());

        // APP-003: DECLINE
        Map<String, Object> app3 = baseValidInput();
        app3.put("applicationId", "APP-003");
        ((Map<String, Object>) app3.get("bureau")).put("score", 604);
        ((Map<String, Object>) app3.get("bureau")).put("overdueAmountInr", 85000);
        ((Map<String, Object>) app3.get("bankStatement")).put("totalCreditsInr", 6100000);
        ((Map<String, Object>) app3.get("bankStatement")).put("bouncedPayments", 5);
        ((Map<String, Object>) app3.get("bankStatement")).put("monthlyNetCashFlowInr", 160000);
        ((Map<String, Object>) app3.get("gst")).put("turnover12MonthsInr", 9000000);
        ((Map<String, Object>) app3.get("gst")).put("returnsFiledOnTime", false);
        var r3 = service.evaluate(app3, testDate);
        assertEquals("DECLINE", r3.decision());
        assertEquals(45.2, r3.dtiPct());
        assertEquals(46.8, r3.stressedDtiPct());
        assertEquals(67.8, r3.bankCreditsToGstTurnoverPct());
    }

    @Test
    @SuppressWarnings("unchecked")
    void verifiesAll14NegativeAndFlagTestCases() {
        // NEG-001: Negative loan amount -> REJECT
        Map<String, Object> neg1 = baseValidInput();
        ((Map<String, Object>) neg1.get("loan")).put("amountInr", -2500000);
        assertEquals("REJECT", service.evaluate(neg1, testDate).action());

        // NEG-002: Zero tenure -> REJECT
        Map<String, Object> neg2 = baseValidInput();
        ((Map<String, Object>) neg2.get("loan")).put("tenureMonths", 0);
        assertEquals("REJECT", service.evaluate(neg2, testDate).action());

        // NEG-003: Interest rate as text -> REJECT
        Map<String, Object> neg3 = baseValidInput();
        ((Map<String, Object>) neg3.get("loan")).put("annualRatePct", "eleven");
        assertEquals("REJECT", service.evaluate(neg3, testDate).action());

        // NEG-004: Empty borrower name -> REJECT
        Map<String, Object> neg4 = baseValidInput();
        neg4.put("borrowerName", "");
        assertEquals("REJECT", service.evaluate(neg4, testDate).action());

        // NEG-005: Credit score out of range (1200) -> REJECT
        Map<String, Object> neg5 = baseValidInput();
        ((Map<String, Object>) neg5.get("bureau")).put("score", 1200);
        assertEquals("REJECT", service.evaluate(neg5, testDate).action());

        // NEG-006: Negative overdue amount -> REJECT
        Map<String, Object> neg6 = baseValidInput();
        ((Map<String, Object>) neg6.get("bureau")).put("overdueAmountInr", -500);
        assertEquals("REJECT", service.evaluate(neg6, testDate).action());

        // NEG-007: Zero net cash flow (divide by zero) -> REJECT
        Map<String, Object> neg7 = baseValidInput();
        ((Map<String, Object>) neg7.get("bankStatement")).put("monthlyNetCashFlowInr", 0);
        assertEquals("REJECT", service.evaluate(neg7, testDate).action());

        // NEG-008: Missing GSTIN -> REJECT
        Map<String, Object> neg8 = baseValidInput();
        ((Map<String, Object>) neg8.get("gst")).put("gstin", null);
        assertEquals("REJECT", service.evaluate(neg8, testDate).action());

        // NEG-009: Cancelled GST registration -> FLAG
        Map<String, Object> neg9 = baseValidInput();
        ((Map<String, Object>) neg9.get("gst")).put("status", "CANCELLED");
        var r9 = service.evaluate(neg9, testDate);
        assertEquals("FLAG", r9.action());
        assertEquals("REVIEW", r9.decision());

        // NEG-010: Impossible date (2026-02-30) -> REJECT
        Map<String, Object> neg10 = baseValidInput();
        ((Map<String, Object>) neg10.get("bureau")).put("reportDate", "2026-02-30");
        assertEquals("REJECT", service.evaluate(neg10, testDate).action());

        // NEG-011: Future bureau report date -> REJECT
        Map<String, Object> neg11 = baseValidInput();
        ((Map<String, Object>) neg11.get("bureau")).put("reportDate", "2027-06-01");
        assertEquals("REJECT", service.evaluate(neg11, testDate).action());

        // NEG-012: Wrong date format (20/12/2026) -> REJECT
        Map<String, Object> neg12 = baseValidInput();
        ((Map<String, Object>) neg12.get("bureau")).put("reportDate", "20/12/2026");
        assertEquals("REJECT", service.evaluate(neg12, testDate).action());

        // NEG-013: Stale bureau report (2025-01-15) -> FLAG
        Map<String, Object> neg13 = baseValidInput();
        ((Map<String, Object>) neg13.get("bureau")).put("reportDate", "2025-01-15");
        var r13 = service.evaluate(neg13, testDate);
        assertEquals("FLAG", r13.action());
        assertEquals("REVIEW", r13.decision());

        // NEG-014: Expired consent (2026-11-30) -> REJECT
        Map<String, Object> neg14 = baseValidInput();
        ((Map<String, Object>) neg14.get("consent")).put("expiresOn", "2026-11-30");
        assertEquals("REJECT", service.evaluate(neg14, testDate).action());
    }
}
