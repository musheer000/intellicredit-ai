package com.intellicredit.service;

import static org.junit.jupiter.api.Assertions.*;

import com.intellicredit.domain.LoanStatus;
import com.intellicredit.dto.LoanDtos.LoanResponse;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class CreditIntelligenceLabServiceTest {

    private final CreditIntelligenceLabService lab = new CreditIntelligenceLabService();

    private LoanResponse sampleLoan() {
        return new LoanResponse(
                701L, 1L, "Aarav Sharma", "aarav@example.com", 2L, "Priya",
                new BigDecimal("45000.00"), 36, "Working Capital",
                new BigDecimal("120000.00"), 755, 86, "AA",
                new BigDecimal("21.00"), new BigDecimal("8.50"), "APPROVE",
                5, "CLEAR", "NONE", LoanStatus.UNDER_REVIEW,
                null, null, null, Instant.now(), Instant.now()
        );
    }

    @Test
    void verifiesAllSevenCreditIntelligenceLabFeatures() {
        // 1. Loan Time Machine
        var tm = lab.simulateLoanTimeMachine(45000, 36, 8.5, 5000, 900, true, true, true);
        assertTrue(((Number) tm.get("tightMonthsCount")).intValue() > 0);

        // 2. Devil's Advocate
        var daApprove = lab.buildDevilsAdvocate(sampleLoan(), "APPROVED");
        assertEquals("ARGUE_AGAINST_APPROVAL", daApprove.get("stance"));
        var daDecline = lab.buildDevilsAdvocate(sampleLoan(), "REJECTED");
        assertEquals("ARGUE_FOR_APPLICANT", daDecline.get("stance"));

        // 3. Evidence-Linked Memo (includes unsupported highlight when no AI docs)
        var cam = lab.buildEvidenceLinkedMemo(sampleLoan());
        assertEquals(4, cam.size());
        assertEquals(false, cam.get(3).get("supported"));

        // 4. Path to Approval
        var path = lab.buildPathToApproval(sampleLoan());
        assertEquals(4, ((List<?>) path.get("steps")).size());

        // 5. Cash-Flow Heartbeat
        var hb = lab.buildCashFlowHeartbeat(10000, 1400, 1);
        assertEquals(6, ((List<?>) hb.get("beats")).size());

        // 6. Money Trail Graph (circular trading detection)
        var trail = lab.analyzeMoneyTrail(null);
        assertEquals(true, trail.get("circularTradingDetected"));

        // 7. Voice Loan Guide (Kannada & grounded Q&A)
        var voiceKn = lab.voiceLoanGuide(sampleLoan(), "kn", "What is the processing fee and GST?");
        assertEquals("kn-IN", voiceKn.get("speechLangCode"));
        assertTrue(String.valueOf(voiceKn.get("groundedAnswer")).contains("GST"));
    }
}
