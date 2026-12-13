package com.intellicredit.controller;

import com.intellicredit.dto.AuthDtos.AuthResponse;
import com.intellicredit.dto.AuthDtos.ChangePasswordRequest;
import com.intellicredit.dto.AuthDtos.LoginRequest;
import com.intellicredit.dto.AuthDtos.RefreshRequest;
import com.intellicredit.dto.AuthDtos.RegisterRequest;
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

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public AuthResponse register(@Valid @RequestBody RegisterRequest request) {
        return authService.register(request);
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
}
