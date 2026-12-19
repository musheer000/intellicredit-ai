package com.intellicredit.service;

import com.intellicredit.domain.Role;
import com.intellicredit.domain.User;
import com.intellicredit.dto.AuthDtos.AuthResponse;
import com.intellicredit.dto.AuthDtos.ChangePasswordRequest;
import com.intellicredit.dto.AuthDtos.LoginRequest;
import com.intellicredit.dto.AuthDtos.RegisterRequest;
import com.intellicredit.dto.AuthDtos.ResetPasswordRequest;
import com.intellicredit.dto.AuthDtos.StaffRegisterRequest;
import com.intellicredit.repository.UserRepository;
import com.intellicredit.security.JwtService;
import io.jsonwebtoken.Claims;
import java.time.Duration;
import java.util.Date;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);
    private static final int MAX_FAILED_ATTEMPTS = 5;
    private static final Duration LOCKOUT_DURATION = Duration.ofMinutes(5);

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final StringRedisTemplate redisTemplate;
    private final OtpEmailService otpEmailService;
    private final String adminEmail;
    private final boolean requireEmailOtp;

    public AuthService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            ObjectProvider<StringRedisTemplate> redisTemplateProvider) {
        this(userRepository, passwordEncoder, jwtService, redisTemplateProvider, null, "intellicreditai.support@gmail.com", false);
    }

    @Autowired
    public AuthService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            ObjectProvider<StringRedisTemplate> redisTemplateProvider,
            ObjectProvider<OtpEmailService> otpEmailServiceProvider,
            @Value("${app.auth.admin-email:intellicreditai.support@gmail.com}") String adminEmail,
            @Value("${app.auth.require-email-otp:true}") boolean requireEmailOtp) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.redisTemplate = redisTemplateProvider.getIfAvailable();
        this.otpEmailService = otpEmailServiceProvider != null ? otpEmailServiceProvider.getIfAvailable() : null;
        this.adminEmail = adminEmail.trim().toLowerCase();
        this.requireEmailOtp = requireEmailOtp;
    }

    public void sendRegistrationOtp(String email, String fullName) {
        String normalizedEmail = email.trim().toLowerCase();
        if (userRepository.existsByEmail(normalizedEmail)) {
            User existing = userRepository.findByEmail(normalizedEmail).orElse(null);
            if (existing != null && ("REMOVED".equals(existing.getApprovalStatus()) || "REACTIVATION_REQUESTED".equals(existing.getApprovalStatus()))) {
                throw new IllegalArgumentException("This account was removed by the Administrator. Please use Sign In -> Request Reactivation to email intellicreditai.support@gmail.com.");
            }
            throw new IllegalArgumentException("Email is already registered: " + normalizedEmail);
        }
        if (otpEmailService == null) {
            throw new IllegalStateException("OTP email service is unavailable");
        }
        otpEmailService.sendOtp("register", normalizedEmail, fullName);
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String normalizedEmail = request.email().trim().toLowerCase();
        if (userRepository.existsByEmail(normalizedEmail)) {
            User existing = userRepository.findByEmail(normalizedEmail).orElse(null);
            if (existing != null && ("REMOVED".equals(existing.getApprovalStatus()) || "REACTIVATION_REQUESTED".equals(existing.getApprovalStatus()))) {
                throw new IllegalArgumentException("This account was removed by the Administrator. Please use Sign In -> Request Reactivation to email intellicreditai.support@gmail.com.");
            }
            throw new IllegalArgumentException("Email is already registered: " + normalizedEmail);
        }
        if (requireEmailOtp && otpEmailService != null) {
            otpEmailService.verifyOtp("register", normalizedEmail, request.otp());
        }
        // Public registration always creates APPLICANT; staff roles require ADMIN provisioning.
        User user = new User(
                request.fullName().trim(),
                normalizedEmail,
                passwordEncoder.encode(request.password()),
                Role.APPLICANT
        );
        if (request.phoneNumber() != null && !request.phoneNumber().isBlank()) {
            user.setPhoneNumber(request.phoneNumber().trim());
        }
        if (request.city() != null && !request.city().isBlank()) {
            user.setCity(request.city().trim());
        }
        if (request.employmentType() != null && !request.employmentType().isBlank()) {
            user.setEmploymentType(request.employmentType().trim());
        }
        if (request.panNumber() != null && !request.panNumber().isBlank()) {
            user.setPanNumber(request.panNumber().trim().toUpperCase());
        }
        user.setEmailVerified(requireEmailOtp);
        user = userRepository.save(user);
        return issueTokens(user);
    }

    @Transactional
    public java.util.Map<String, Object> registerStaffPending(StaffRegisterRequest request) {
        if (request.role() != Role.LOAN_OFFICER && request.role() != Role.UNDERWRITER) {
            throw new IllegalArgumentException("Staff registration is only permitted for LOAN_OFFICER or UNDERWRITER.");
        }
        String normalizedEmail = request.email().trim().toLowerCase();
        if (userRepository.existsByEmail(normalizedEmail)) {
            User existing = userRepository.findByEmail(normalizedEmail).orElse(null);
            if (existing != null && ("REMOVED".equals(existing.getApprovalStatus()) || "REACTIVATION_REQUESTED".equals(existing.getApprovalStatus()))) {
                throw new IllegalArgumentException("This account was removed by the Administrator. Please use Sign In -> Request Reactivation to email intellicreditai.support@gmail.com.");
            }
            throw new IllegalArgumentException("Email is already registered: " + normalizedEmail);
        }
        if (requireEmailOtp && otpEmailService != null) {
            otpEmailService.verifyOtp("register", normalizedEmail, request.otp());
        }
        User staff = new User(
                request.fullName().trim(),
                normalizedEmail,
                passwordEncoder.encode(request.password()),
                request.role()
        );
        if (request.phoneNumber() != null && !request.phoneNumber().isBlank()) {
            staff.setPhoneNumber(request.phoneNumber().trim());
        }
        if (request.city() != null && !request.city().isBlank()) {
            staff.setCity(request.city().trim());
        }
        if (request.employeeId() != null && !request.employeeId().isBlank()) {
            staff.setEmployeeId(request.employeeId().trim().toUpperCase());
        }
        staff.setEmailVerified(requireEmailOtp);
        staff.setApprovalStatus("PENDING_APPROVAL");
        staff = userRepository.save(staff);
        return java.util.Map.of(
                "status", "PENDING_APPROVAL",
                "userId", staff.getId(),
                "message", "Staff account created and awaiting Sole Admin approval before login."
        );
    }

    public void sendForgotPasswordOtp(String email) {
        String normalizedEmail = email.trim().toLowerCase();
        if (normalizedEmail.equals(adminEmail)) {
            throw new IllegalArgumentException("Password reset via OTP is disabled for the sole Admin account.");
        }
        User user = userRepository.findByEmail(normalizedEmail)
                .orElseThrow(() -> new IllegalArgumentException("No account found for email: " + normalizedEmail));
        if (otpEmailService == null) {
            throw new IllegalStateException("OTP email service is unavailable");
        }
        otpEmailService.sendOtp("reset", normalizedEmail, user.getFullName());
    }

    @Transactional
    public void resetPassword(ResetPasswordRequest request) {
        String normalizedEmail = request.email().trim().toLowerCase();
        if (normalizedEmail.equals(adminEmail)) {
            throw new IllegalArgumentException("Password reset via OTP is disabled for the sole Admin account.");
        }
        User user = userRepository.findByEmail(normalizedEmail)
                .orElseThrow(() -> new IllegalArgumentException("No account found for email: " + normalizedEmail));
        if (otpEmailService == null) {
            throw new IllegalStateException("OTP email service is unavailable");
        }
        otpEmailService.verifyOtp("reset", normalizedEmail, request.otp());
        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        userRepository.save(user);
        clearFailedAttempts(normalizedEmail);
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        String normalizedEmail = request.email().trim().toLowerCase();
        checkLoginLockout(normalizedEmail);

        User user = userRepository.findByEmail(normalizedEmail).orElse(null);
        if (user == null || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            recordFailedAttempt(normalizedEmail);
            throw new IllegalArgumentException("Invalid email or password");
        }
        if ("PENDING_APPROVAL".equals(user.getApprovalStatus())) {
            throw new IllegalArgumentException("Your staff account is awaiting Sole Admin approval.");
        }
        if ("REMOVED".equals(user.getApprovalStatus())) {
            throw new IllegalArgumentException("Your account was removed by the Administrator. Request reactivation to email intellicreditai.support@gmail.com.");
        }
        if ("REACTIVATION_REQUESTED".equals(user.getApprovalStatus())) {
            throw new IllegalArgumentException("Your reactivation request has been emailed to the Administrator and is awaiting approval.");
        }
        if ("REJECTED".equals(user.getApprovalStatus())) {
            throw new IllegalArgumentException("Your account request was declined by the Administrator.");
        }

        clearFailedAttempts(normalizedEmail);
        return issueTokens(user);
    }

    @Transactional
    public java.util.Map<String, String> requestReactivation(String email, String reason) {
        String normalizedEmail = email.trim().toLowerCase();
        User user = userRepository.findByEmail(normalizedEmail)
                .orElseThrow(() -> new IllegalArgumentException("No account found for email: " + normalizedEmail));
        if (!"REMOVED".equals(user.getApprovalStatus()) && !"REACTIVATION_REQUESTED".equals(user.getApprovalStatus())) {
            throw new IllegalArgumentException("Account is not in a removed state.");
        }
        user.setApprovalStatus("REACTIVATION_REQUESTED");
        userRepository.save(user);
        if (otpEmailService != null) {
            otpEmailService.sendAdminReactivationRequestEmail(
                    adminEmail,
                    user.getFullName(),
                    user.getEmail(),
                    user.getRole().name(),
                    reason
            );
        }
        return java.util.Map.of(
                "status", "REACTIVATION_REQUESTED",
                "message", "Reactivation request emailed to Administrator (" + adminEmail + "). You can sign in once approved."
        );
    }

    @Transactional(readOnly = true)
    public AuthResponse refresh(String refreshToken) {
        if (redisTemplate == null || refreshToken == null || refreshToken.isBlank()) {
            throw new IllegalArgumentException("Invalid or expired refresh token");
        }
        String key = "auth:refresh:" + refreshToken.trim();
        String email = redisTemplate.opsForValue().get(key);
        if (email == null) {
            throw new IllegalArgumentException("Invalid or expired refresh token");
        }
        // Single-use refresh token rotation
        redisTemplate.delete(key);
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
        return issueTokens(user);
    }

    public void logout(String bearerHeader, String refreshToken) {
        if (redisTemplate == null) return;
        if (bearerHeader != null && bearerHeader.startsWith("Bearer ")) {
            try {
                Claims claims = jwtService.parseClaims(bearerHeader.substring(7));
                String jti = claims.getId();
                Date exp = claims.getExpiration();
                if (jti != null && exp != null) {
                    long ttlMs = Math.max(1000L, exp.getTime() - System.currentTimeMillis());
                    redisTemplate.opsForValue().set("auth:revoked:" + jti, "1", Duration.ofMillis(ttlMs));
                }
            } catch (Exception ignored) {
            }
        }
        if (refreshToken != null && !refreshToken.isBlank()) {
            redisTemplate.delete("auth:refresh:" + refreshToken.trim());
        }
    }

    @Transactional
    public void changePassword(String email, ChangePasswordRequest req) {
        User user = userRepository.findByEmail(email.toLowerCase())
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
        if (!passwordEncoder.matches(req.currentPassword(), user.getPasswordHash())) {
            throw new IllegalArgumentException("Current password is incorrect");
        }
        user.setPasswordHash(passwordEncoder.encode(req.newPassword()));
        userRepository.save(user);
    }

    private AuthResponse issueTokens(User user) {
        String accessToken = jwtService.generateToken(user);
        String refreshToken = UUID.randomUUID().toString();
        if (redisTemplate != null) {
            try {
                redisTemplate.opsForValue().set(
                        "auth:refresh:" + refreshToken,
                        user.getEmail(),
                        Duration.ofDays(7)
                );
            } catch (Exception ex) {
                log.debug("Redis refresh token save skipped: {}", ex.getMessage());
            }
        }
        return new AuthResponse(
                accessToken,
                refreshToken,
                user.getId(),
                user.getFullName(),
                user.getEmail(),
                user.getRole(),
                user.getPhoneNumber(),
                user.getCity()
        );
    }

    private void checkLoginLockout(String email) {
        if (redisTemplate == null) return;
        try {
            String val = redisTemplate.opsForValue().get("auth:fail:" + email);
            if (val != null && Integer.parseInt(val) >= MAX_FAILED_ATTEMPTS) {
                throw new IllegalStateException("Account temporarily locked due to too many failed login attempts. Try again in 5 minutes.");
            }
        } catch (IllegalStateException ex) {
            throw ex;
        } catch (Exception ex) {
            log.debug("Redis lockout check skipped: {}", ex.getMessage());
        }
    }

    private void recordFailedAttempt(String email) {
        if (redisTemplate == null) return;
        try {
            String key = "auth:fail:" + email;
            Long count = redisTemplate.opsForValue().increment(key);
            if (count != null && count == 1L) {
                redisTemplate.expire(key, LOCKOUT_DURATION);
            }
        } catch (Exception ex) {
            log.debug("Redis failed attempt tracking skipped: {}", ex.getMessage());
        }
    }

    private void clearFailedAttempts(String email) {
        if (redisTemplate == null) return;
        try {
            redisTemplate.delete("auth:fail:" + email);
        } catch (Exception ex) {
            log.debug("Redis clear failed attempts skipped: {}", ex.getMessage());
        }
    }

    @Transactional(readOnly = true)
    public java.util.Map<String, Object> getProfile(String email) {
        User user = userRepository.findByEmail(email.trim().toLowerCase())
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
        return toProfileMap(user);
    }

    @Transactional
    public java.util.Map<String, Object> updateProfile(String email, java.util.Map<String, String> updates) {
        User user = userRepository.findByEmail(email.trim().toLowerCase())
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
        if (updates.containsKey("fullName") && updates.get("fullName") != null && !updates.get("fullName").isBlank()) {
            user.setFullName(updates.get("fullName").trim());
        }
        if (updates.containsKey("phoneNumber")) {
            String phone = updates.get("phoneNumber");
            user.setPhoneNumber(phone != null && !phone.isBlank() ? phone.trim() : null);
        }
        if (updates.containsKey("city")) {
            String city = updates.get("city");
            user.setCity(city != null && !city.isBlank() ? city.trim() : null);
        }
        if (updates.containsKey("employmentType")) {
            String emp = updates.get("employmentType");
            user.setEmploymentType(emp != null && !emp.isBlank() ? emp.trim() : null);
        }
        if (updates.containsKey("panNumber")) {
            String pan = updates.get("panNumber");
            user.setPanNumber(pan != null && !pan.isBlank() ? pan.trim().toUpperCase() : null);
        }
        user = userRepository.save(user);
        return toProfileMap(user);
    }

    private java.util.Map<String, Object> toProfileMap(User user) {
        java.util.Map<String, Object> m = new java.util.LinkedHashMap<>();
        m.put("id", user.getId());
        m.put("fullName", user.getFullName());
        m.put("email", user.getEmail());
        m.put("role", user.getRole().name());
        m.put("phoneNumber", user.getPhoneNumber() != null ? user.getPhoneNumber() : "");
        m.put("city", user.getCity() != null ? user.getCity() : "");
        m.put("employmentType", user.getEmploymentType() != null ? user.getEmploymentType() : "");
        m.put("panNumber", user.getPanNumber() != null ? user.getPanNumber() : "");
        m.put("employeeId", user.getEmployeeId() != null ? user.getEmployeeId() : "");
        m.put("emailVerified", user.isEmailVerified());
        m.put("approvalStatus", user.getApprovalStatus());
        m.put("createdAt", user.getCreatedAt().toString());
        return m;
    }
}
