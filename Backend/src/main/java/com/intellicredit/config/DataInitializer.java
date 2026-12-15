package com.intellicredit.config;

import com.intellicredit.domain.PolicyDocument;
import com.intellicredit.domain.Role;
import com.intellicredit.domain.User;
import com.intellicredit.repository.PolicyDocumentRepository;
import com.intellicredit.repository.UserRepository;
import com.intellicredit.service.PolicyRagService;
import java.util.List;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.password.PasswordEncoder;

@Configuration
@ConditionalOnProperty(name = "app.seed-demo-data", havingValue = "true", matchIfMissing = true)
public class DataInitializer {

    @Bean
    CommandLineRunner seedDemoData(
            UserRepository userRepository,
            PolicyDocumentRepository policyRepository,
            PolicyRagService policyRagService,
            PasswordEncoder passwordEncoder,
            @org.springframework.beans.factory.annotation.Value("${app.auth.admin-email:intellicreditai.support@gmail.com}") String adminEmail,
            @org.springframework.beans.factory.annotation.Value("${app.auth.admin-password:}") String adminPassword) {
        return args -> {
            String normalizedAdmin = adminEmail.trim().toLowerCase();
            if (adminPassword != null && !adminPassword.isBlank()) {
                User soleAdmin = userRepository.findByEmail(normalizedAdmin)
                        .orElseGet(() -> new User("IntelliCredit Admin", normalizedAdmin, passwordEncoder.encode(adminPassword), Role.ADMIN));
                soleAdmin.setRole(Role.ADMIN);
                soleAdmin.setPasswordHash(passwordEncoder.encode(adminPassword));
                soleAdmin.setEmailVerified(true);
                userRepository.save(soleAdmin);
            }
            userRepository.findByEmail("admin@intellicredit.ai").ifPresent(legacyAdmin -> {
                if (legacyAdmin.getRole() == Role.ADMIN) {
                    legacyAdmin.setRole(Role.APPLICANT);
                    userRepository.save(legacyAdmin);
                }
            });

            List<User> demoUsers = List.of(
                    new User("Priya Nair (Loan Officer)", "officer@intellicredit.ai", passwordEncoder.encode("Password123!"), Role.LOAN_OFFICER),
                    new User("Marcus Vance (Underwriter)", "underwriter@intellicredit.ai", passwordEncoder.encode("Password123!"), Role.UNDERWRITER),
                    new User("Alex Rivera (Applicant)", "applicant@intellicredit.ai", passwordEncoder.encode("Password123!"), Role.APPLICANT)
            );
            for (User demo : demoUsers) {
                if (userRepository.findByEmail(demo.getEmail()).isEmpty()) {
                    userRepository.save(demo);
                }
            }

            if (policyRepository.count() == 0) {
                List<PolicyDocument> defaults = policyRepository.saveAll(List.of(
                        new PolicyDocument(
                                "Minimum Credit Score & Tiering Policy",
                                "POL-CR-101",
                                "Prime unsecured personal and SME loans require a minimum credit score of 700. "
                                        + "Scores between 640 and 699 require secondary underwriter review and income verification. "
                                        + "Applications below 600 are ineligible for automated approval."
                        ),
                        new PolicyDocument(
                                "Debt-to-Income (DTI) & Income Verification",
                                "POL-DTI-204",
                                "Maximum allowable Debt-to-Income (DTI) ratio is 43% for standard term loans. "
                                        + "Applicants requesting over $50,000 must submit 2 recent pay stubs or audited tax returns."
                        ),
                        new PolicyDocument(
                                "KYC & Anti-Money Laundering Compliance",
                                "POL-KYC-309",
                                "All loan applications must pass automated KYC identity verification and sanctions screening "
                                        + "before funds disbursement. Audit logs must be retained for 7 years."
                        )
                ));
                defaults.forEach(policyRagService::indexDocumentQuietly);
            }
        };
    }
}
