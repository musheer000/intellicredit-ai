package com.intellicredit.dto;

import com.intellicredit.domain.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public class AuthDtos {

    public static final String STRONG_PASSWORD_REGEX =
            "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)(?=.*[^A-Za-z0-9]).{8,100}$";
    public static final String STRONG_PASSWORD_MSG =
            "Password must be 8+ chars with uppercase, lowercase, number, and special character.";

    public record SendOtpRequest(
            @NotBlank @Email @Size(max = 180) String email,
            @Size(max = 120) String fullName
    ) {}

    public record RegisterRequest(
            @NotBlank @Size(min = 2, max = 120) String fullName,
            @NotBlank @Email @Size(max = 180) String email,
            @NotBlank @Pattern(regexp = STRONG_PASSWORD_REGEX, message = STRONG_PASSWORD_MSG) String password,
            @Size(max = 25) String phoneNumber,
            @Size(max = 80) String city,
            @Size(max = 40) String employmentType,
            @Size(max = 16) String panNumber,
            @Size(max = 10) String otp
    ) {
        public RegisterRequest(String fullName, String email, String password) {
            this(fullName, email, password, null, null, null, null, null);
        }

        public RegisterRequest(String fullName, String email, String password, String phoneNumber, String city, String otp) {
            this(fullName, email, password, phoneNumber, city, null, null, otp);
        }
    }

    public record StaffRegisterRequest(
            @NotBlank @Size(min = 2, max = 120) String fullName,
            @NotBlank @Email @Size(max = 180) String email,
            @NotBlank @Pattern(regexp = STRONG_PASSWORD_REGEX, message = STRONG_PASSWORD_MSG) String password,
            @jakarta.validation.constraints.NotNull Role role,
            @Size(max = 25) String phoneNumber,
            @Size(max = 80) String city,
            @Size(max = 40) String employeeId,
            @Size(max = 10) String otp
    ) {}

    public record LoginRequest(
            @NotBlank @Email String email,
            @NotBlank String password
    ) {}

    public record ForgotPasswordRequest(
            @NotBlank @Email @Size(max = 180) String email
    ) {}

    public record ResetPasswordRequest(
            @NotBlank @Email @Size(max = 180) String email,
            @NotBlank @Size(min = 6, max = 6) String otp,
            @NotBlank @Pattern(regexp = STRONG_PASSWORD_REGEX, message = STRONG_PASSWORD_MSG) String newPassword
    ) {}

    public record RefreshRequest(@NotBlank String refreshToken) {}

    public record ChangePasswordRequest(
            @NotBlank String currentPassword,
            @NotBlank @Pattern(regexp = STRONG_PASSWORD_REGEX, message = STRONG_PASSWORD_MSG) String newPassword
    ) {}

    public record AuthResponse(
            String token,
            String refreshToken,
            Long userId,
            String fullName,
            String email,
            Role role,
            String phoneNumber,
            String city
    ) {
        public AuthResponse(String token, String refreshToken, Long userId, String fullName, String email, Role role) {
            this(token, refreshToken, userId, fullName, email, role, null, null);
        }
    }
}
