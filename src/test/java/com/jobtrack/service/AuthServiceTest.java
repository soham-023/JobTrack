package com.jobtrack.service;

import com.jobtrack.dto.request.LoginRequest;
import com.jobtrack.dto.request.RegisterRequest;
import com.jobtrack.dto.response.AuthResponse;
import com.jobtrack.entity.User;
import com.jobtrack.entity.enums.Role;
import com.jobtrack.exception.DuplicateResourceException;
import com.jobtrack.exception.UnauthorizedException;
import com.jobtrack.repository.UserRepository;
import com.jobtrack.security.JwtService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private JwtService jwtService;

    @Mock
    private AuthenticationManager authenticationManager;

    @InjectMocks
    private AuthService authService;

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("Registering stores a trimmed, lower-cased email and an encoded password")
    void registerNormalisesEmailAndEncodesPassword() {
        when(userRepository.existsByEmail("jane@example.com")).thenReturn(false);
        when(passwordEncoder.encode("secret123")).thenReturn("hashed");
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        when(jwtService.generateToken(any(User.class))).thenReturn("jwt-token");

        AuthResponse response = authService.register(new RegisterRequest("  Jane@Example.COM ", "secret123", "  Jane Doe "));

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(captor.capture());
        assertThat(captor.getValue().getEmail()).isEqualTo("jane@example.com");
        assertThat(captor.getValue().getPassword()).isEqualTo("hashed");
        assertThat(captor.getValue().getFullName()).isEqualTo("Jane Doe");
        assertThat(response.getToken()).isEqualTo("jwt-token");
    }

    @Test
    @DisplayName("Registering an email that differs only in case from an existing one is rejected")
    void registerRejectsDuplicateEmail() {
        when(userRepository.existsByEmail("jane@example.com")).thenReturn(true);

        assertThatThrownBy(() -> authService.register(new RegisterRequest("JANE@example.com", "secret123", "Jane")))
                .isInstanceOf(DuplicateResourceException.class)
                .hasMessageContaining("jane@example.com");
        verify(userRepository, never()).save(any());
    }

    @Test
    @DisplayName("Login authenticates and looks up the user by the normalised email")
    void loginUsesNormalisedEmail() {
        User user = new User("jane@example.com", "hashed", "Jane", Role.ROLE_USER);
        when(userRepository.findByEmail("jane@example.com")).thenReturn(Optional.of(user));
        when(jwtService.generateToken(user)).thenReturn("jwt-token");

        AuthResponse response = authService.login(new LoginRequest(" Jane@Example.com", "secret123"));

        ArgumentCaptor<UsernamePasswordAuthenticationToken> captor =
                ArgumentCaptor.forClass(UsernamePasswordAuthenticationToken.class);
        verify(authenticationManager).authenticate(captor.capture());
        assertThat(captor.getValue().getPrincipal()).isEqualTo("jane@example.com");
        assertThat(response.getToken()).isEqualTo("jwt-token");
    }

    @Test
    @DisplayName("Email normalisation does not depend on the JVM default locale")
    void normalizeEmailIsLocaleIndependent() {
        Locale original = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"));
            assertThat(AuthService.normalizeEmail("INFO@EXAMPLE.COM")).isEqualTo("info@example.com");
        } finally {
            Locale.setDefault(original);
        }
        assertThat(AuthService.normalizeEmail(null)).isNull();
    }

    @Test
    @DisplayName("Without an authenticated principal the current user lookup is unauthorized")
    void currentUserRequiresAuthentication() {
        assertThatThrownBy(() -> authService.getCurrentAuthenticatedUser())
                .isInstanceOf(UnauthorizedException.class);
    }

    @Test
    @DisplayName("The authenticated User principal is returned without a database lookup")
    void currentUserReturnsPrincipal() {
        User user = new User("jane@example.com", "hashed", "Jane", Role.ROLE_USER);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, List.of()));

        assertThat(authService.getCurrentAuthenticatedUser()).isSameAs(user);
        verify(userRepository, never()).findByEmail(any());
    }
}
