package com.intellicredit.controller;

import com.intellicredit.dto.AuthDtos.AuthResponse;
import com.intellicredit.dto.AuthDtos.ChangePasswordRequest;
import com.intellicredit.dto.AuthDtos.ForgotPasswordRequest;
import com.intellicredit.dto.AuthDtos.LoginRequest;
import com.intellicredit.dto.AuthDtos.RefreshRequest;
import com.intellicredit.dto.AuthDtos.RegisterRequest;
import com.intellicredit.dto.AuthDtos.ResetPasswordRequest;
import com.intellicredit.dto.AuthDtos.SendOtpRequest;
import com.intellicredit.dto.AuthDtos.StaffRegisterRequest;
import com.intellicredit.service.AuthService;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/send-register-otp")
    public Map<String, String> sendRegisterOtp(@Valid @RequestBody SendOtpRequest request) {
        authService.sendRegistrationOtp(request.email(), request.fullName());
        return Map.of("status", "otp_sent");
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public AuthResponse register(@Valid @RequestBody RegisterRequest request) {
        return authService.register(request);
    }

    @PostMapping("/register-staff")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> registerStaff(@Valid @RequestBody StaffRegisterRequest request) {
        return authService.registerStaffPending(request);
    }

    @PostMapping("/forgot-password")
    public Map<String, String> forgotPassword(@Valid @RequestBody ForgotPasswordRequest request) {
        authService.sendForgotPasswordOtp(request.email());
        return Map.of("status", "reset_otp_sent");
    }

    @PostMapping("/reset-password")
    public Map<String, String> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        authService.resetPassword(request);
        return Map.of("status", "password_reset_success");
    }

    @PostMapping("/request-reactivation")
    public Map<String, String> requestReactivation(@RequestBody Map<String, String> body) {
        String email = body.get("email");
        if (email == null || email.isBlank()) {
            throw new IllegalArgumentException("Email is required.");
        }
        return authService.requestReactivation(email, body.get("reason"));
    }

    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest request) {
        return authService.login(request);
    }

    @PostMapping("/refresh")
    public AuthResponse refresh(@Valid @RequestBody RefreshRequest request) {
        return authService.refresh(request.refreshToken());
    }

    @PostMapping("/logout")
    public Map<String, String> logout(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authHeader,
            @RequestBody(required = false) Map<String, String> body) {
        String refreshToken = body != null ? body.get("refreshToken") : null;
        authService.logout(authHeader, refreshToken);
        return Map.of("status", "logged_out");
    }

    @PostMapping("/change-password")
    public Map<String, String> changePassword(
            @Valid @RequestBody ChangePasswordRequest request,
            Authentication auth) {
        if (auth == null) {
            throw new IllegalArgumentException("Authentication required");
        }
        authService.changePassword(auth.getName(), request);
        return Map.of("status", "password_updated");
    }

    @GetMapping("/me")
    public Map<String, Object> getMyProfile(Authentication auth) {
        if (auth == null) {
            throw new IllegalArgumentException("Authentication required");
        }
        return authService.getProfile(auth.getName());
    }

    @PatchMapping("/me")
    public Map<String, Object> updateMyProfile(
            @RequestBody Map<String, String> updates,
            Authentication auth) {
        if (auth == null) {
            throw new IllegalArgumentException("Authentication required");
        }
        return authService.updateProfile(auth.getName(), updates);
    }
}
