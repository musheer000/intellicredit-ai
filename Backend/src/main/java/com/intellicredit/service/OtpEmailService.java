package com.intellicredit.service;

import jakarta.mail.internet.MimeMessage;
import java.net.http.HttpClient;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

/**
 * Generates, caches (5-minute TTL in Redis), verifies, and delivers
 * 6-digit security OTP codes via SMTP (Gmail App Password).
 */
@Service
public class OtpEmailService {

    private static final Logger log = LoggerFactory.getLogger(OtpEmailService.class);
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Duration OTP_TTL = Duration.ofMinutes(5);
    private static final Duration COOLDOWN_TTL = Duration.ofSeconds(30);
    private static final int MAX_VERIFY_ATTEMPTS = 5;

    private final JavaMailSender mailSender;
    private final StringRedisTemplate redisTemplate;
    private final String fromAddress;
    private final String mailPassword;
    private final String mailWebhookUrl;
    private final RestClient restClient;

    public OtpEmailService(
            ObjectProvider<JavaMailSender> mailSenderProvider,
            ObjectProvider<StringRedisTemplate> redisTemplateProvider,
            @Value("${spring.mail.username:intellicreditai.support@gmail.com}") String fromAddress,
            @Value("${spring.mail.password:}") String mailPassword,
            @Value("${app.auth.mail-webhook-url:}") String mailWebhookUrl) {
        this.mailSender = mailSenderProvider.getIfAvailable();
        this.redisTemplate = redisTemplateProvider.getIfAvailable();
        this.fromAddress = fromAddress;
        this.mailPassword = mailPassword;
        this.mailWebhookUrl = mailWebhookUrl;
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
        this.restClient = RestClient.builder()
                .requestFactory(new JdkClientHttpRequestFactory(httpClient))
                .build();
    }

    public void sendOtp(String purpose, String email, String recipientName) {
        String normalized = email.trim().toLowerCase();
        if (redisTemplate == null) {
            throw new IllegalStateException("OTP verification store (Redis) is unavailable");
        }
        String cooldownKey = "otp:cooldown:" + purpose + ":" + normalized;
        if (Boolean.TRUE.equals(redisTemplate.hasKey(cooldownKey))) {
            throw new IllegalArgumentException("Please wait 30 seconds before requesting another OTP.");
        }

        String otp = String.format("%06d", RANDOM.nextInt(1_000_000));
        String otpKey = "otp:code:" + purpose + ":" + normalized;
        String attemptsKey = "otp:attempts:" + purpose + ":" + normalized;

        redisTemplate.opsForValue().set(otpKey, otp, OTP_TTL);
        redisTemplate.delete(attemptsKey);
        redisTemplate.opsForValue().set(cooldownKey, "1", COOLDOWN_TTL);

        dispatchHtmlEmail(purpose, normalized, recipientName, otp);
    }

    public void verifyOtp(String purpose, String email, String submittedOtp) {
        String normalized = email.trim().toLowerCase();
        if (submittedOtp == null || !submittedOtp.trim().matches("^[0-9]{6}$")) {
            throw new IllegalArgumentException("Please enter a valid 6-digit verification OTP.");
        }
        if (redisTemplate == null) {
            throw new IllegalStateException("OTP verification store (Redis) is unavailable");
        }

        String otpKey = "otp:code:" + purpose + ":" + normalized;
        String attemptsKey = "otp:attempts:" + purpose + ":" + normalized;
        String expected = redisTemplate.opsForValue().get(otpKey);
        if (expected == null) {
            throw new IllegalArgumentException("OTP has expired or was not requested. Please request a new OTP.");
        }

        Long attempts = redisTemplate.opsForValue().increment(attemptsKey);
        if (attempts != null && attempts == 1L) {
            redisTemplate.expire(attemptsKey, OTP_TTL);
        }
        if (attempts != null && attempts > MAX_VERIFY_ATTEMPTS) {
            redisTemplate.delete(otpKey);
            throw new IllegalArgumentException("Too many incorrect OTP attempts. Please request a new OTP.");
        }

        if (!expected.equals(submittedOtp.trim())) {
            throw new IllegalArgumentException("Incorrect verification OTP. Please check your email.");
        }

        redisTemplate.delete(otpKey);
        redisTemplate.delete(attemptsKey);
    }

    public void sendStaffWelcomeEmail(String toEmail, String fullName, String role, String employeeId) {
        String safeName = (fullName == null || fullName.isBlank()) ? "Team Member" : fullName.trim();
        String safeEmp = (employeeId == null || employeeId.isBlank()) ? "ASSIGNED-ON-DESK" : employeeId.trim();
        String subject = "IntelliCredit AI — Your " + role + " Account Is Ready";
        String html = """
                <div style="font-family: 'Segoe UI', Arial, sans-serif; background:#0b0b0e; color:#f5f5f7; padding:32px; max-width:540px; margin:0 auto; border-radius:16px; border:1px solid #2b2b36;">
                  <h2 style="margin:0 0 8px; color:#e6c36a;">Welcome to IntelliCredit AI Desk</h2>
                  <p style="color:#d1d5db; font-size:14px; line-height:1.6;">
                    Hello %s,<br/>
                    Your official staff account has been provisioned by the Sole Administrator.
                  </p>
                  <div style="background:#141418; border:1px solid #e6c36a; border-radius:12px; padding:16px; margin:16px 0; font-size:14px;">
                    <div><strong>Role:</strong> %s</div>
                    <div><strong>Employee ID:</strong> %s</div>
                    <div><strong>Login Email:</strong> %s</div>
                  </div>
                  <p style="color:#9ca3af; font-size:12px;">
                    Sign in at <a href="https://intellicredit-ai-psi.vercel.app" style="color:#e6c36a;">intellicredit-ai-psi.vercel.app</a> using the temporary password provided by your Administrator and change it from the top bar.
                  </p>
                </div>
                """.formatted(safeName, role, safeEmp, toEmail);
        try {
            if (mailWebhookUrl != null && !mailWebhookUrl.isBlank()) {
                restClient.post()
                        .uri(mailWebhookUrl.trim())
                        .body(Map.of("to", toEmail, "subject", subject, "html", html))
                        .retrieve()
                        .toBodilessEntity();
            }
        } catch (Exception ex) {
            log.warn("Staff welcome email skipped for {}: {}", toEmail, ex.getMessage());
        }
    }

    public void sendAdminReactivationRequestEmail(String adminEmail, String userName, String userEmail, String role, String reason) {
        String safeReason = (reason == null || reason.isBlank()) ? "No reason provided." : reason.trim().replace("<", "&lt;").replace(">", "&gt;");
        String subject = "IntelliCredit AI — Account Reactivation Request: " + userEmail;
        String html = """
                <div style="font-family: 'Segoe UI', Arial, sans-serif; background:#0b0b0e; color:#f5f5f7; padding:32px; max-width:540px; margin:0 auto; border-radius:16px; border:1px solid #2b2b36;">
                  <h2 style="margin:0 0 8px; color:#e6c36a;">Account Reactivation Request</h2>
                  <p style="color:#d1d5db; font-size:14px; line-height:1.6;">
                    A previously removed user has requested to reactivate their IntelliCredit AI account:
                  </p>
                  <div style="background:#141418; border:1px solid #e6c36a; border-radius:12px; padding:16px; margin:16px 0; font-size:14px;">
                    <div><strong>Name:</strong> %s</div>
                    <div><strong>Email:</strong> %s</div>
                    <div><strong>Role:</strong> %s</div>
                    <div><strong>Reason:</strong> %s</div>
                  </div>
                  <p style="color:#9ca3af; font-size:12px;">
                    Sign in to the <strong>Admin Console</strong> at <a href="https://intellicredit-ai-psi.vercel.app" style="color:#e6c36a;">intellicredit-ai-psi.vercel.app</a> and go to <strong>Admin &amp; Telemetry</strong> to Approve or Decline this request.
                  </p>
                </div>
                """.formatted(userName, userEmail, role, safeReason);
        try {
            if (mailWebhookUrl != null && !mailWebhookUrl.isBlank()) {
                restClient.post()
                        .uri(mailWebhookUrl.trim())
                        .body(Map.of("to", adminEmail, "subject", subject, "html", html))
                        .retrieve()
                        .toBodilessEntity();
            }
        } catch (Exception ex) {
            log.warn("Admin reactivation email failed for {}: {}", userEmail, ex.getMessage());
            throw new IllegalStateException("Unable to notify Administrator by email right now.");
        }
    }

    private void dispatchHtmlEmail(String purpose, String toEmail, String name, String otp) {
        boolean hasWebhook = mailWebhookUrl != null && !mailWebhookUrl.isBlank();
        if (!hasWebhook && (mailSender == null || mailPassword == null || mailPassword.isBlank())) {
            throw new IllegalStateException("Email service is not configured. Contact intellicreditai.support@gmail.com.");
        }
        boolean isReset = "reset".equalsIgnoreCase(purpose);
        String subject = isReset
                ? "IntelliCredit AI — Password Reset Security Code (" + otp + ")"
                : "IntelliCredit AI — Verify Your Email Address (" + otp + ")";
        String title = isReset ? "Password Reset Verification" : "Confirm Your IntelliCredit Account";
        String subtitle = isReset
                ? "Use this one-time security code to reset your password. If you did not request this, ignore this email."
                : "Enter this 6-digit verification code to activate your IntelliCredit AI profile.";
        String safeName = (name == null || name.isBlank()) ? "Valued User" : name.trim().replace("<", "&lt;").replace(">", "&gt;");

        String html = """
                <div style="font-family: 'Segoe UI', Arial, sans-serif; background:#0b0b0e; color:#f5f5f7; padding:32px; max-width:540px; margin:0 auto; border-radius:16px; border:1px solid #2b2b36;">
                  <div style="display:flex; align-items:center; gap:12px; margin-bottom:20px;">
                    <div style="background:#e6c36a; color:#111115; font-weight:800; padding:8px 12px; border-radius:10px; font-size:16px;">IC</div>
                    <div>
                      <div style="font-size:18px; font-weight:700; color:#f5f5f7;">IntelliCredit AI</div>
                      <div style="font-size:12px; color:#9ca3af;">Private Credit &amp; Underwriting Desk</div>
                    </div>
                  </div>
                  <h2 style="margin:0 0 8px; color:#e6c36a; font-size:20px;">%s</h2>
                  <p style="margin:0 0 18px; color:#d1d5db; font-size:14px; line-height:1.55;">Hello %s,<br/>%s</p>
                  <div style="background:#141418; border:1px solid #e6c36a; border-radius:12px; padding:18px; text-align:center; margin:18px 0;">
                    <div style="font-size:11px; letter-spacing:2px; text-transform:uppercase; color:#9ca3af; margin-bottom:6px;">One-Time Security Code (Valid 5 Minutes)</div>
                    <div style="font-size:34px; font-weight:800; letter-spacing:8px; color:#e6c36a;">%s</div>
                  </div>
                  <p style="margin:16px 0 0; font-size:12px; color:#9ca3af; line-height:1.5;">
                    Never share this code with anyone. IntelliCredit staff will never ask for your OTP or password.<br/>
                    Support: <a href="mailto:intellicreditai.support@gmail.com" style="color:#e6c36a;">intellicreditai.support@gmail.com</a>
                  </p>
                </div>
                """.formatted(title, safeName, subtitle, otp);

        if (mailWebhookUrl != null && !mailWebhookUrl.isBlank()) {
            try {
                restClient.post()
                        .uri(mailWebhookUrl.trim())
                        .body(Map.of("to", toEmail, "subject", subject, "html", html))
                        .retrieve()
                        .toBodilessEntity();
                log.info("Sent {} OTP email via HTTPS webhook to {}", purpose, toEmail);
                return;
            } catch (Exception ex) {
                log.error("HTTPS mail webhook failed for {}: {}", toEmail, ex.getMessage());
                throw new IllegalStateException("Unable to deliver OTP email via HTTPS relay.");
            }
        }

        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, "UTF-8");
            helper.setFrom(fromAddress, "IntelliCredit AI Security");
            helper.setTo(toEmail);
            helper.setSubject(subject);
            helper.setText(html, true);
            mailSender.send(message);
            log.info("Sent {} OTP email to {}", purpose, toEmail);
        } catch (Exception ex) {
            log.error("Failed to send {} OTP email to {}: {}", purpose, toEmail, ex.getMessage());
            throw new IllegalStateException("Unable to deliver OTP email right now (outbound SMTP may be blocked on free cloud hosting).");
        }
    }
}
