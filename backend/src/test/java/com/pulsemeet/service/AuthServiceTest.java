package com.pulsemeet.service;

import com.pulsemeet.dto.auth.*;
import com.pulsemeet.exception.*;
import com.pulsemeet.mapper.UserMapper;
import com.pulsemeet.model.EmailOtp;
import com.pulsemeet.model.User;
import com.pulsemeet.repository.EmailOtpRepository;
import com.pulsemeet.repository.UserRepository;
import com.pulsemeet.security.InputSanitizer;
import com.pulsemeet.security.JwtService;
import com.pulsemeet.security.TokenHashUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock private UserRepository userRepository;
    @Mock private EmailOtpRepository emailOtpRepository;
    @Mock private RefreshTokenService refreshTokenService;
    @Mock private MailService mailService;

    private PasswordEncoder passwordEncoder;
    private JwtService jwtService;
    private AuthService authService;

    @BeforeEach
    void setUp() {
        passwordEncoder = new BCryptPasswordEncoder(4);
        jwtService = new JwtService("test-jwt-secret-key-must-be-at-least-32-bytes-long", 900000L);
        authService = new AuthService(
                userRepository,
                emailOtpRepository,
                passwordEncoder,
                jwtService,
                refreshTokenService,
                mailService,
                new UserMapper(),
                new InputSanitizer(),
                10,
                5
        );
    }

    @Test
    void register_createsUnverifiedUserAndSendsOtp() {
        when(userRepository.existsByEmailIgnoreCase("alice@example.com")).thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId("user-1");
            return u;
        });

        MessageResponse resp = authService.register(new RegisterRequest("Alice <b>Smith</b>", "Alice@Example.com", "Password123!"));

        assertThat(resp.message()).contains("Registration successful");
        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(userCaptor.capture());
        assertThat(userCaptor.getValue().getEmail()).isEqualTo("alice@example.com");
        assertThat(userCaptor.getValue().getName()).isEqualTo("Alice Smith");
        assertThat(userCaptor.getValue().isEmailVerified()).isFalse();

        verify(emailOtpRepository).save(any(EmailOtp.class));
        verify(mailService).sendVerificationOtp(eq("alice@example.com"), eq("Alice Smith"), anyString(), eq(10));
    }

    @Test
    void register_throwsConflictWhenEmailExists() {
        when(userRepository.existsByEmailIgnoreCase("alice@example.com")).thenReturn(true);

        assertThatThrownBy(() -> authService.register(new RegisterRequest("Alice", "alice@example.com", "Password123!")))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void verifyOtp_marksUserVerifiedAndIssuesTokens() {
        User user = new User();
        user.setId("user-1");
        user.setEmail("alice@example.com");
        user.setName("Alice");
        user.setEmailVerified(false);

        EmailOtp otp = new EmailOtp();
        otp.setEmail("alice@example.com");
        otp.setOtpHash(TokenHashUtil.sha256Hex("123456"));
        otp.setExpiresAt(Instant.now().plus(5, ChronoUnit.MINUTES));
        otp.setAttempts(0);
        otp.setConsumed(false);

        when(userRepository.findByEmailIgnoreCase("alice@example.com")).thenReturn(Optional.of(user));
        when(emailOtpRepository.findTopByEmailIgnoreCaseAndConsumedFalseOrderByCreatedAtDesc("alice@example.com"))
                .thenReturn(Optional.of(otp));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        when(refreshTokenService.issueRefreshToken("user-1")).thenReturn("raw-refresh-token");

        AuthResponse auth = authService.verifyOtp(new VerifyOtpRequest("alice@example.com", "123456"));

        assertThat(auth.accessToken()).isNotBlank();
        assertThat(auth.refreshToken()).isEqualTo("raw-refresh-token");
        assertThat(auth.user().emailVerified()).isTrue();
        assertThat(otp.isConsumed()).isTrue();
    }

    @Test
    void verifyOtp_incrementsAttemptsOnWrongCode() {
        User user = new User();
        user.setId("user-1");
        user.setEmail("alice@example.com");
        user.setEmailVerified(false);

        EmailOtp otp = new EmailOtp();
        otp.setEmail("alice@example.com");
        otp.setOtpHash(TokenHashUtil.sha256Hex("654321"));
        otp.setExpiresAt(Instant.now().plus(5, ChronoUnit.MINUTES));
        otp.setAttempts(0);

        when(userRepository.findByEmailIgnoreCase("alice@example.com")).thenReturn(Optional.of(user));
        when(emailOtpRepository.findTopByEmailIgnoreCaseAndConsumedFalseOrderByCreatedAtDesc("alice@example.com"))
                .thenReturn(Optional.of(otp));

        assertThatThrownBy(() -> authService.verifyOtp(new VerifyOtpRequest("alice@example.com", "123456")))
                .isInstanceOf(BadRequestException.class);
        assertThat(otp.getAttempts()).isEqualTo(1);
    }

    @Test
    void login_rejectsUnverifiedEmail() {
        User user = new User();
        user.setId("user-1");
        user.setEmail("alice@example.com");
        user.setPasswordHash(passwordEncoder.encode("Password123!"));
        user.setEmailVerified(false);

        when(userRepository.findByEmailIgnoreCase("alice@example.com")).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> authService.login(new LoginRequest("alice@example.com", "Password123!")))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void login_succeedsWithValidCredentials() {
        User user = new User();
        user.setId("user-1");
        user.setName("Alice");
        user.setEmail("alice@example.com");
        user.setPasswordHash(passwordEncoder.encode("Password123!"));
        user.setEmailVerified(true);

        when(userRepository.findByEmailIgnoreCase("alice@example.com")).thenReturn(Optional.of(user));
        when(refreshTokenService.issueRefreshToken("user-1")).thenReturn("refresh-1");

        AuthResponse response = authService.login(new LoginRequest("alice@example.com", "Password123!"));

        assertThat(response.accessToken()).isNotBlank();
        assertThat(response.refreshToken()).isEqualTo("refresh-1");
        assertThat(jwtService.extractUserId(response.accessToken())).isEqualTo("user-1");
    }

    @Test
    void refresh_rotatesAndIssuesNewAccessToken() {
        User user = new User();
        user.setId("user-1");
        user.setName("Alice");
        user.setEmail("alice@example.com");

        when(refreshTokenService.rotateRefreshToken("old-refresh"))
                .thenReturn(new RefreshTokenService.RotationResult("user-1", "new-refresh"));
        when(userRepository.findById("user-1")).thenReturn(Optional.of(user));

        AuthResponse response = authService.refresh(new RefreshTokenRequest("old-refresh"));

        assertThat(response.refreshToken()).isEqualTo("new-refresh");
        assertThat(jwtService.extractUserId(response.accessToken())).isEqualTo("user-1");
    }

    @Test
    void resendOtp_sendsNewOtpForUnverifiedUser() {
        User user = new User();
        user.setId("user-1");
        user.setName("Alice");
        user.setEmail("alice@example.com");
        user.setEmailVerified(false);

        when(userRepository.findByEmailIgnoreCase("alice@example.com")).thenReturn(Optional.of(user));

        MessageResponse resp = authService.resendOtp(new ResendOtpRequest("alice@example.com"));

        assertThat(resp.message()).contains("new verification code");
        verify(emailOtpRepository).deleteByEmailIgnoreCase("alice@example.com");
        verify(emailOtpRepository).save(any(EmailOtp.class));
    }

    @Test
    void verifyOtp_throwsOnExpiredOrMaxAttempts() {
        User user = new User();
        user.setId("user-1");
        user.setEmail("alice@example.com");
        user.setEmailVerified(false);

        EmailOtp expired = new EmailOtp();
        expired.setExpiresAt(Instant.now().minus(1, ChronoUnit.MINUTES));

        when(userRepository.findByEmailIgnoreCase("alice@example.com")).thenReturn(Optional.of(user));
        when(emailOtpRepository.findTopByEmailIgnoreCaseAndConsumedFalseOrderByCreatedAtDesc("alice@example.com"))
                .thenReturn(Optional.of(expired));

        assertThatThrownBy(() -> authService.verifyOtp(new VerifyOtpRequest("alice@example.com", "123456")))
                .isInstanceOf(BadRequestException.class);
        assertThat(expired.isConsumed()).isTrue();
    }

    @Test
    void authenticateGoogleUser_createsAndVerifiesNewUser() {
        when(userRepository.findByGoogleId("g-123")).thenReturn(Optional.empty());
        when(userRepository.findByEmailIgnoreCase("alice@example.com")).thenReturn(Optional.empty());
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId("u-google");
            return u;
        });
        when(refreshTokenService.issueRefreshToken("u-google")).thenReturn("refresh-g");

        AuthResponse auth = authService.authenticateGoogleUser(
                "g-123", "Alice@Example.com", "Alice", "https://lh3.googleusercontent.com/a.png");

        assertThat(auth.user().emailVerified()).isTrue();
        assertThat(auth.refreshToken()).isEqualTo("refresh-g");
    }

    @Test
    void logout_revokesRefreshToken() {
        authService.logout("raw-refresh");
        verify(refreshTokenService).revokeByRawToken("raw-refresh");
    }

    @Test
    void registerAndResendOtp_exposeDynamicOtpOnlyWhenEnabled() {
        AuthService devAuthService = new AuthService(
                userRepository, emailOtpRepository, passwordEncoder, jwtService,
                refreshTokenService, mailService, new UserMapper(), new InputSanitizer(),
                10, 5, true
        );
        when(userRepository.existsByEmailIgnoreCase("dev@example.com")).thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId("u-dev");
            return u;
        });

        MessageResponse regResp = devAuthService.register(new RegisterRequest("Dev User", "dev@example.com", "Password123!"));
        assertThat(regResp.devOtp()).matches("\\d{6}");

        User unverified = new User();
        unverified.setId("u-dev");
        unverified.setName("Dev User");
        unverified.setEmail("dev@example.com");
        unverified.setEmailVerified(false);
        when(userRepository.findByEmailIgnoreCase("dev@example.com")).thenReturn(Optional.of(unverified));

        MessageResponse resendDev = devAuthService.resendOtp(new ResendOtpRequest("dev@example.com"));
        assertThat(resendDev.devOtp()).matches("\\d{6}");

        MessageResponse resendProd = authService.resendOtp(new ResendOtpRequest("dev@example.com"));
        assertThat(resendProd.devOtp()).isNull();

        when(mailService.shouldFallbackOtpInApp()).thenReturn(true);
        when(mailService.sendVerificationOtp(anyString(), anyString(), anyString(), anyInt())).thenReturn(false);
        MessageResponse fallbackResp = authService.resendOtp(new ResendOtpRequest("dev@example.com"));
        assertThat(fallbackResp.devOtp()).matches("\\d{6}");

        when(mailService.sendVerificationOtp(anyString(), anyString(), anyString(), anyInt())).thenReturn(true);
        MessageResponse deliveredResp = authService.resendOtp(new ResendOtpRequest("dev@example.com"));
        assertThat(deliveredResp.devOtp()).isNull();
    }
}
