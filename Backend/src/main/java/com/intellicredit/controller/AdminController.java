package com.intellicredit.controller;

import com.intellicredit.client.ResilientRiskGateway;
import com.intellicredit.domain.Role;
import com.intellicredit.domain.User;
import com.intellicredit.repository.AuditLogRepository;
import com.intellicredit.repository.FeedbackRepository;
import com.intellicredit.repository.LoanApplicationRepository;
import com.intellicredit.repository.UserRepository;
import com.intellicredit.service.OtpEmailService;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.lang.management.ManagementFactory;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping({"/api/admin", "/api/v1/admin"})
public class AdminController {

    public record UserSummary(Long id, String fullName, String email, Role role, String phoneNumber, String city, String employeeId, String approvalStatus) {
        public UserSummary(Long id, String fullName, String email, Role role) {
            this(id, fullName, email, role, null, null, null, "APPROVED");
        }

        public UserSummary(Long id, String fullName, String email, Role role, String phoneNumber, String city, String employeeId) {
            this(id, fullName, email, role, phoneNumber, city, employeeId, "APPROVED");
        }
    }

    public record CreateStaffRequest(
            @NotBlank @Size(min = 2, max = 120) String fullName,
            @NotBlank @Email @Size(max = 180) String email,
            @NotBlank @Size(min = 8, max = 100) String password,
            @NotNull Role role,
            @Size(max = 25) String phoneNumber,
            @Size(max = 80) String city,
            @Size(max = 40) String employeeId
    ) {}

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final MeterRegistry meterRegistry;
    private final ResilientRiskGateway resilientRiskGateway;
    private final OtpEmailService otpEmailService;
    private final AuditLogRepository auditLogRepository;
    private final LoanApplicationRepository loanRepository;
    private final FeedbackRepository feedbackRepository;

    public AdminController(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            ObjectProvider<MeterRegistry> meterRegistryProvider,
            ResilientRiskGateway resilientRiskGateway,
            ObjectProvider<OtpEmailService> otpEmailServiceProvider,
            ObjectProvider<AuditLogRepository> auditLogRepositoryProvider,
            ObjectProvider<LoanApplicationRepository> loanRepositoryProvider,
            ObjectProvider<FeedbackRepository> feedbackRepositoryProvider) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.meterRegistry = meterRegistryProvider.getIfAvailable();
        this.resilientRiskGateway = resilientRiskGateway;
        this.otpEmailService = otpEmailServiceProvider.getIfAvailable();
        this.auditLogRepository = auditLogRepositoryProvider.getIfAvailable();
        this.loanRepository = loanRepositoryProvider.getIfAvailable();
        this.feedbackRepository = feedbackRepositoryProvider.getIfAvailable();
    }

    @GetMapping("/users")
    @PreAuthorize("hasRole('ADMIN')")
    public List<UserSummary> listUsers() {
        return userRepository.findAll().stream()
                .filter(u -> !"REMOVED".equals(u.getApprovalStatus()))
                .map(u -> new UserSummary(u.getId(), u.getFullName(), u.getEmail(), u.getRole(), u.getPhoneNumber(), u.getCity(), u.getEmployeeId(), u.getApprovalStatus()))
                .toList();
    }

    @GetMapping("/pending-staff")
    @PreAuthorize("hasRole('ADMIN')")
    public List<UserSummary> listPendingStaff() {
        return userRepository.findAll().stream()
                .filter(u -> "PENDING_APPROVAL".equals(u.getApprovalStatus()) || "REACTIVATION_REQUESTED".equals(u.getApprovalStatus()))
                .map(u -> new UserSummary(u.getId(), u.getFullName(), u.getEmail(), u.getRole(), u.getPhoneNumber(), u.getCity(), u.getEmployeeId(), u.getApprovalStatus()))
                .toList();
    }

    @PatchMapping("/users/{id}/approve")
    @PreAuthorize("hasRole('ADMIN')")
    public UserSummary approveStaff(@PathVariable Long id) {
        User u = userRepository.findById(id).orElseThrow(() -> new IllegalArgumentException("User not found"));
        u.setApprovalStatus("APPROVED");
        u = userRepository.save(u);
        if (otpEmailService != null) {
            otpEmailService.sendStaffWelcomeEmail(u.getEmail(), u.getFullName(), u.getRole().name(), u.getEmployeeId());
        }
        return new UserSummary(u.getId(), u.getFullName(), u.getEmail(), u.getRole(), u.getPhoneNumber(), u.getCity(), u.getEmployeeId(), u.getApprovalStatus());
    }

    @PatchMapping("/users/{id}/reject")
    @PreAuthorize("hasRole('ADMIN')")
    public UserSummary rejectStaff(@PathVariable Long id) {
        User u = userRepository.findById(id).orElseThrow(() -> new IllegalArgumentException("User not found"));
        u.setApprovalStatus("REJECTED");
        u = userRepository.save(u);
        return new UserSummary(u.getId(), u.getFullName(), u.getEmail(), u.getRole(), u.getPhoneNumber(), u.getCity(), u.getEmployeeId(), u.getApprovalStatus());
    }

    @PatchMapping("/users/{id}/remove")
    @PreAuthorize("hasRole('ADMIN')")
    public Map<String, Object> removeUserProfile(@PathVariable Long id) {
        User u = userRepository.findById(id).orElseThrow(() -> new IllegalArgumentException("User not found"));
        if (u.getRole() == Role.ADMIN) {
            throw new IllegalArgumentException("Sole Admin profile cannot be removed.");
        }
        u.setApprovalStatus("REMOVED");
        userRepository.save(u);
        return Map.of("status", "REMOVED", "userId", u.getId(), "email", u.getEmail());
    }

    @GetMapping("/officers")
    @PreAuthorize("hasAnyRole('LOAN_OFFICER', 'UNDERWRITER', 'ADMIN')")
    public List<UserSummary> listOfficers() {
        return userRepository.findByRole(Role.LOAN_OFFICER).stream()
                .map(u -> new UserSummary(u.getId(), u.getFullName(), u.getEmail(), u.getRole()))
                .toList();
    }

    @PostMapping("/users")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    public UserSummary createStaffUser(@Valid @RequestBody CreateStaffRequest request) {
        if (request.role() == Role.ADMIN) {
            throw new IllegalArgumentException("Only one Admin account (intellicreditai.support@gmail.com) is permitted.");
        }
        String normalizedEmail = request.email().trim().toLowerCase();
        if (userRepository.existsByEmail(normalizedEmail)) {
            throw new IllegalArgumentException("Email is already registered: " + normalizedEmail);
        }
        User newStaff = new User(
                request.fullName().trim(),
                normalizedEmail,
                passwordEncoder.encode(request.password()),
                request.role()
        );
        if (request.phoneNumber() != null && !request.phoneNumber().isBlank()) {
            newStaff.setPhoneNumber(request.phoneNumber().trim());
        }
        if (request.city() != null && !request.city().isBlank()) {
            newStaff.setCity(request.city().trim());
        }
        if (request.employeeId() != null && !request.employeeId().isBlank()) {
            newStaff.setEmployeeId(request.employeeId().trim().toUpperCase());
        }
        newStaff.setEmailVerified(true);
        User saved = userRepository.save(newStaff);
        if (otpEmailService != null) {
            otpEmailService.sendStaffWelcomeEmail(saved.getEmail(), saved.getFullName(), saved.getRole().name(), saved.getEmployeeId());
        }
        return new UserSummary(saved.getId(), saved.getFullName(), saved.getEmail(), saved.getRole(), saved.getPhoneNumber(), saved.getCity(), saved.getEmployeeId());
    }

    @GetMapping("/telemetry")
    @PreAuthorize("hasRole('ADMIN')")
    public Map<String, Object> getTelemetry() {
        Runtime rt = Runtime.getRuntime();
        long usedMb = (rt.totalMemory() - rt.freeMemory()) / (1024 * 1024);
        long maxMb = rt.maxMemory() / (1024 * 1024);
        long uptimeSec = ManagementFactory.getRuntimeMXBean().getUptime() / 1000;
        String riskSource = String.valueOf(resilientRiskGateway.fetchLoanRiskEvents(1L).getOrDefault("source", "unknown"));

        return Map.of(
                "javaVersion", System.getProperty("java.version"),
                "uptimeSeconds", uptimeSec,
                "jvmUsedMemoryMb", usedMb,
                "jvmMaxMemoryMb", maxMb,
                "riskServiceStatus", "risk-service-graphql".equals(riskSource) ? "ONLINE" : "FALLBACK",
                "loansCreatedMetric", counterValue("intellicredit.loans.created"),
                "loansApprovedMetric", counterValue("intellicredit.loans.approved"),
                "fraudAlertsMetric", counterValue("intellicredit.fraud.alerts")
        );
    }

    private double counterValue(String name) {
        if (meterRegistry == null) return 0.0;
        Counter c = meterRegistry.find(name).counter();
        return c != null ? c.count() : 0.0;
    }

    @PostMapping("/reset-data")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public Map<String, Object> resetAllNonAdminData() {
        long deletedAudits = auditLogRepository != null ? auditLogRepository.count() : 0;
        if (auditLogRepository != null) auditLogRepository.deleteAllInBatch();

        long deletedLoans = loanRepository != null ? loanRepository.count() : 0;
        if (loanRepository != null) loanRepository.deleteAllInBatch();

        long deletedFeedback = feedbackRepository != null ? feedbackRepository.count() : 0;
        if (feedbackRepository != null) feedbackRepository.deleteAllInBatch();

        List<User> nonAdmins = userRepository.findAll().stream()
                .filter(u -> u.getRole() != Role.ADMIN)
                .toList();
        userRepository.deleteAllInBatch(nonAdmins);

        return Map.of(
                "status", "RESET_COMPLETE",
                "deletedAuditLogs", deletedAudits,
                "deletedLoans", deletedLoans,
                "deletedFeedback", deletedFeedback,
                "deletedUsers", nonAdmins.size(),
                "remainingUsers", userRepository.count()
        );
    }
}
