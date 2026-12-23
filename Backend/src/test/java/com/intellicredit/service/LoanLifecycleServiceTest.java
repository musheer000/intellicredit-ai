package com.intellicredit.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.intellicredit.domain.LoanLifecycleRecord;
import com.intellicredit.domain.LoanStatus;
import com.intellicredit.dto.LoanDtos.LoanResponse;
import com.intellicredit.repository.AuditLogRepository;
import com.intellicredit.repository.LoanLifecycleRepository;
import com.intellicredit.repository.ModelDecisionLogRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

class LoanLifecycleServiceTest {

    @Test
    void enforcesSanctionESignMakerCheckerDisbursementAndCoolingOffExit() {
        LoanLifecycleRepository repo = mock(LoanLifecycleRepository.class);
        AuditLogRepository auditRepo = mock(AuditLogRepository.class);
        ModelDecisionLogRepository modelRepo = mock(ModelDecisionLogRepository.class);

        LoanLifecycleRecord record = new LoanLifecycleRecord(501L);
        when(repo.findByLoanId(501L)).thenReturn(Optional.of(record));
        when(repo.save(any(LoanLifecycleRecord.class))).thenAnswer(inv -> inv.getArgument(0));

        LoanLifecycleService service = new LoanLifecycleService(repo, auditRepo, modelRepo);
        LoanResponse approvedLoan = new LoanResponse(
                501L, 1L, "Aarav Sharma", "aarav@example.com", 2L, "Officer",
                new BigDecimal("100000.00"), 36, "Working Capital",
                new BigDecimal("250000.00"), 760, 88, "AAA",
                new BigDecimal("18.00"), new BigDecimal("10.00"), "APPROVE",
                5, "CLEAR", "NONE", LoanStatus.APPROVED,
                null, null, "Approved", Instant.now(), Instant.now()
        );

        // 1. Applicant accepts KFS & e-signs
        var afterSign = service.acceptSanction(approvedLoan, "Aarav Sharma", true, "aarav@example.com");
        assertEquals("ACCEPTED", afterSign.get("sanctionStatus"));

        // 2. Maker initiates disbursement
        var afterMaker = service.initiateDisbursement(approvedLoan, "123456789012", "HDFC0001234", true, "officer@example.com");
        assertEquals("MAKER_INITIATED", afterMaker.get("disbursementStatus"));

        // 3. Same user cannot act as Checker
        assertThrows(AccessDeniedException.class, () -> service.approveDisbursement(approvedLoan, "officer@example.com"));

        // 4. Different Underwriter approves disbursement
        var afterChecker = service.approveDisbursement(approvedLoan, "underwriter@example.com");
        assertEquals("DISBURSED", afterChecker.get("disbursementStatus"));
        assertEquals("ACTIVE", afterChecker.get("accountState"));

        // 5. E-Mandate + Part-payment + Cooling-off exit
        service.registerEmandate(approvedLoan, "aarav@example.com");
        var afterPay = service.recordPayment(approvedLoan, new BigDecimal("10000.00"), "PART_PAYMENT", "aarav@example.com");
        assertEquals(new BigDecimal("90000.00"), afterPay.get("outstandingPrincipal"));

        var afterExit = service.exitCoolingOff(approvedLoan, 2, "aarav@example.com");
        assertEquals("CLOSED_COOLING_OFF", afterExit.get("accountState"));
        assertEquals(BigDecimal.ZERO, afterExit.get("outstandingPrincipal"));
    }
}
