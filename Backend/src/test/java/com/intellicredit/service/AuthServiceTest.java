package com.intellicredit.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.intellicredit.domain.Role;
import com.intellicredit.domain.User;
import com.intellicredit.dto.AuthDtos.AuthResponse;
import com.intellicredit.dto.AuthDtos.LoginRequest;
import com.intellicredit.dto.AuthDtos.RegisterRequest;
import com.intellicredit.repository.UserRepository;
import com.intellicredit.security.JwtService;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private ObjectProvider<StringRedisTemplate> redisProvider;

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
    private final JwtService jwtService = new JwtService("TestJwtSecretKeyMustBeAtLeast32BytesLong2026!", 3600000L);

    private AuthService authService;

    @BeforeEach
    void setUp() {
        when(redisProvider.getIfAvailable()).thenReturn(null);
        authService = new AuthService(userRepository, passwordEncoder, jwtService, redisProvider);
    }

    @Test
    void register_alwaysAssignsApplicantRole() {
        when(userRepository.existsByEmail("newuser@example.com")).thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        AuthResponse response = authService.register(
                new RegisterRequest("New User", "NewUser@Example.com", "StrongPass123!")
        );

        assertThat(response.role()).isEqualTo(Role.APPLICANT);
        assertThat(response.email()).isEqualTo("newuser@example.com");
    }

    @Test
    void login_rejectsInvalidPassword() {
        User user = new User("Alex", "alex@example.com", passwordEncoder.encode("CorrectPass123!"), Role.APPLICANT);
        when(userRepository.findByEmail("alex@example.com")).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> authService.login(new LoginRequest("alex@example.com", "WrongPass!")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Invalid email or password");
    }
}
