package com.intellicredit.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.intellicredit.domain.AuditLog;
import com.intellicredit.domain.LoanApplication;
import com.intellicredit.domain.LoanStatus;
import com.intellicredit.domain.Role;
import com.intellicredit.domain.User;
import com.intellicredit.dto.LoanDtos.CreateLoanRequest;
import com.intellicredit.dto.LoanDtos.DecisionRequest;
import com.intellicredit.dto.LoanDtos.LoanResponse;
import com.intellicredit.kafka.LoanEventProducer;
import com.intellicredit.repository.AuditLogRepository;
import com.intellicredit.repository.LoanApplicationRepository;
import com.intellicredit.repository.UserRepository;
import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class LoanServiceTest {

    @Mock
    private LoanApplicationRepository loanRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private AuditLogRepository auditLogRepository;

    @Mock
    private LoanEventProducer eventProducer;

    private final CreditScoringEngine creditScoringEngine = new CreditScoringEngine();
    private final FraudDetectionEngine fraudDetectionEngine = new FraudDetectionEngine(
            new org.springframework.beans.factory.ObjectProvider<>() {
                @Override public org.springframework.data.redis.core.StringRedisTemplate getObject(Object... args) { return null; }
                @Override public org.springframework.data.redis.core.StringRedisTemplate getIfAvailable() { return null; }
                @Override public org.springframework.data.redis.core.StringRedisTemplate getIfUnique() { return null; }
                @Override public org.springframework.data.redis.core.StringRedisTemplate getObject() { return null; }
            }
    );

    private LoanService loanService;

    @org.junit.jupiter.api.BeforeEach
    void setUp() {
        loanService = new LoanService(
                loanRepository,
                userRepository,
                auditLogRepository,
                eventProducer,
                creditScoringEngine,
                fraudDetectionEngine
        );
    }

    @Test
    void createLoan_savesApplicationWritesAuditAndPublishesKafkaEvents() {
        User applicant = new User("Alex Rivera", "applicant@intellicredit.ai", "hash", Role.APPLICANT);
        when(userRepository.findByEmail("applicant@intellicredit.ai")).thenReturn(Optional.of(applicant));
        when(loanRepository.save(any(LoanApplication.class))).thenAnswer(inv -> inv.getArgument(0));

        CreateLoanRequest request = new CreateLoanRequest(
                new BigDecimal("25000.00"),
                36,
                "Equipment Financing",
                new BigDecimal("95000.00"),
                745,
                "Paystub verified: $7,916/month"
        );

        LoanResponse response = loanService.createLoan(request, "applicant@intellicredit.ai");

        assertThat(response.status()).isEqualTo(LoanStatus.SUBMITTED);
        assertThat(response.requestedAmount()).isEqualByComparingTo("25000.00");
        verify(auditLogRepository).save(any(AuditLog.class));
        verify(eventProducer).publishLoanEvent(any());
        verify(eventProducer).publishDocumentVerification(any());
    }

    @Test
    void decideLoan_updatesStatusAndPublishesNotification() {
        User applicant = new User("Alex Rivera", "applicant@intellicredit.ai", "hash", Role.APPLICANT);
        LoanApplication existing = new LoanApplication(
                applicant,
                new BigDecimal("15000.00"),
                24,
                "Working Capital",
                new BigDecimal("85000.00"),
                730,
                null
        );
        when(loanRepository.findByIdWithUsers(1L)).thenReturn(Optional.of(existing));
        when(loanRepository.save(any(LoanApplication.class))).thenAnswer(inv -> inv.getArgument(0));

        LoanResponse response = loanService.decideLoan(
                1L,
                new DecisionRequest(LoanStatus.APPROVED, "Meets POL-CR-101 prime tier"),
                "underwriter@intellicredit.ai"
        );

        assertThat(response.status()).isEqualTo(LoanStatus.APPROVED);
        assertThat(response.decisionNotes()).contains("POL-CR-101");
        verify(auditLogRepository).save(any(AuditLog.class));
        verify(eventProducer).publishNotification(any());
    }
}
