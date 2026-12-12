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
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Locale;
import java.util.Set;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final EmailOtpRepository emailOtpRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final RefreshTokenService refreshTokenService;
    private final MailService mailService;
    private final UserMapper userMapper;
    private final InputSanitizer inputSanitizer;
    private final int otpExpirationMinutes;
    private final int otpMaxAttempts;
    private final boolean exposeOtpInResponse;

    public AuthService(
            UserRepository userRepository,
            EmailOtpRepository emailOtpRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            RefreshTokenService refreshTokenService,
            MailService mailService,
            UserMapper userMapper,
            InputSanitizer inputSanitizer,
            int otpExpirationMinutes,
            int otpMaxAttempts
    ) {
        this(
                userRepository,
                emailOtpRepository,
                passwordEncoder,
                jwtService,
                refreshTokenService,
                mailService,
                userMapper,
                inputSanitizer,
                otpExpirationMinutes,
                otpMaxAttempts,
                false
        );
    }

    @Autowired
    public AuthService(
            UserRepository userRepository,
            EmailOtpRepository emailOtpRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            RefreshTokenService refreshTokenService,
            MailService mailService,
            UserMapper userMapper,
            InputSanitizer inputSanitizer,
            @Value("${app.otp.expiration-minutes}") int otpExpirationMinutes,
            @Value("${app.otp.max-attempts}") int otpMaxAttempts,
            @Value("${app.otp.expose-in-response:false}") boolean exposeOtpInResponse
    ) {
        this.userRepository = userRepository;
        this.emailOtpRepository = emailOtpRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.refreshTokenService = refreshTokenService;
        this.mailService = mailService;
        this.userMapper = userMapper;
        this.inputSanitizer = inputSanitizer;
        this.otpExpirationMinutes = otpExpirationMinutes;
        this.otpMaxAttempts = otpMaxAttempts;
        this.exposeOtpInResponse = exposeOtpInResponse;
    }

    public MessageResponse register(RegisterRequest request) {
        String email = normalizeEmail(request.email());
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new ConflictException("EMAIL_EXISTS", "An account with this email already exists");
        }

        String sanitizedName = inputSanitizer.sanitizePlainText(request.name());
        if (sanitizedName == null || sanitizedName.length() < 2) {
            throw new BadRequestException("INVALID_NAME", "Name must contain at least 2 valid characters");
        }

        User user = new User();
        user.setName(sanitizedName);
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setAbout("Hey there! I am using PulseMeet.");
        user.setEmailVerified(false);
        user.setRoles(Set.of("ROLE_USER"));
        userRepository.save(user);

        String rawOtp = issueAndSendOtp(user);
        return new MessageResponse(
                "Registration successful. Please check your email for the 6-digit verification code.",
                rawOtp
        );
    }

    public AuthResponse verifyOtp(VerifyOtpRequest request) {
        String email = normalizeEmail(request.email());
        User user = userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new ResourceNotFoundException("USER_NOT_FOUND", "Account not found"));

        if (user.isEmailVerified()) {
            return buildAuthResponse(user);
        }

        EmailOtp otpRecord = emailOtpRepository
                .findTopByEmailIgnoreCaseAndConsumedFalseOrderByCreatedAtDesc(email)
                .orElseThrow(() -> new BadRequestException("OTP_NOT_FOUND", "No active verification code found. Please request a new one."));

        if (otpRecord.getExpiresAt().isBefore(Instant.now())) {
            otpRecord.setConsumed(true);
            emailOtpRepository.save(otpRecord);
            throw new BadRequestException("OTP_EXPIRED", "Verification code has expired. Please request a new one.");
        }

        if (otpRecord.getAttempts() >= otpMaxAttempts) {
            otpRecord.setConsumed(true);
            emailOtpRepository.save(otpRecord);
            throw new BadRequestException("OTP_MAX_ATTEMPTS", "Maximum verification attempts exceeded. Please request a new code.");
        }

        String candidateHash = TokenHashUtil.sha256Hex(request.otp());
        boolean matches = MessageDigest.isEqual(
                candidateHash.getBytes(StandardCharsets.UTF_8),
                otpRecord.getOtpHash().getBytes(StandardCharsets.UTF_8)
        );

        if (!matches) {
            otpRecord.setAttempts(otpRecord.getAttempts() + 1);
            emailOtpRepository.save(otpRecord);
            throw new BadRequestException("OTP_INVALID", "Invalid verification code");
        }

        otpRecord.setConsumed(true);
        emailOtpRepository.save(otpRecord);

        user.setEmailVerified(true);
        user = userRepository.save(user);
        return buildAuthResponse(user);
    }

    public MessageResponse resendOtp(ResendOtpRequest request) {
        String email = normalizeEmail(request.email());
        User user = userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new ResourceNotFoundException("USER_NOT_FOUND", "Account not found"));

        if (user.isEmailVerified()) {
            return new MessageResponse("Email is already verified");
        }

        String rawOtp = issueAndSendOtp(user);
        return new MessageResponse(
                "A new verification code has been sent to your email.",
                rawOtp
        );
    }

    public AuthResponse login(LoginRequest request) {
        String email = normalizeEmail(request.email());
        User user = userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new UnauthorizedException("INVALID_CREDENTIALS", "Invalid email or password"));

        if (user.getPasswordHash() == null || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new UnauthorizedException("INVALID_CREDENTIALS", "Invalid email or password");
        }

        if (!user.isEmailVerified()) {
            throw new ForbiddenException("EMAIL_NOT_VERIFIED", "Please verify your email address before signing in");
        }

        return buildAuthResponse(user);
    }

    public AuthResponse refresh(RefreshTokenRequest request) {
        RefreshTokenService.RotationResult rotated = refreshTokenService.rotateRefreshToken(request.refreshToken());
        User user = userRepository.findById(rotated.userId())
                .orElseThrow(() -> new UnauthorizedException("USER_NOT_FOUND", "User account no longer exists"));
        String accessToken = jwtService.generateAccessToken(user);
        return new AuthResponse(
                accessToken,
                rotated.newRefreshToken(),
                jwtService.getAccessExpirationMs(),
                userMapper.toSummaryDto(user)
        );
    }

    public void logout(String rawRefreshToken) {
        refreshTokenService.revokeByRawToken(rawRefreshToken);
    }

    public AuthResponse authenticateGoogleUser(String googleId, String email, String name, String avatarUrl) {
        String normalizedEmail = normalizeEmail(email);
        User user = userRepository.findByGoogleId(googleId)
                .or(() -> userRepository.findByEmailIgnoreCase(normalizedEmail))
                .orElseGet(User::new);

        if (user.getId() == null) {
            user.setEmail(normalizedEmail);
            user.setName(inputSanitizer.sanitizePlainText(name != null ? name : normalizedEmail));
            user.setAvatarUrl(inputSanitizer.sanitizeUrl(avatarUrl));
            user.setAbout("Hey there! I am using PulseMeet.");
            user.setRoles(Set.of("ROLE_USER"));
        } else if (user.getAvatarUrl() == null && avatarUrl != null) {
            user.setAvatarUrl(inputSanitizer.sanitizeUrl(avatarUrl));
        }

        user.setGoogleId(googleId);
        user.setEmailVerified(true);
        user = userRepository.save(user);
        return buildAuthResponse(user);
    }

    private String issueAndSendOtp(User user) {
        emailOtpRepository.deleteByEmailIgnoreCase(user.getEmail());

        String rawOtp = TokenHashUtil.generateNumericOtp(6);
        EmailOtp otp = new EmailOtp();
        otp.setEmail(user.getEmail());
        otp.setOtpHash(TokenHashUtil.sha256Hex(rawOtp));
        otp.setExpiresAt(Instant.now().plus(otpExpirationMinutes, ChronoUnit.MINUTES));
        otp.setAttempts(0);
        otp.setConsumed(false);
        emailOtpRepository.save(otp);

        boolean delivered = mailService.sendVerificationOtp(user.getEmail(), user.getName(), rawOtp, otpExpirationMinutes);
        boolean includeInResponse = exposeOtpInResponse || (!delivered && mailService.shouldFallbackOtpInApp());
        return includeInResponse ? rawOtp : null;
    }

    private AuthResponse buildAuthResponse(User user) {
        String accessToken = jwtService.generateAccessToken(user);
        String refreshToken = refreshTokenService.issueRefreshToken(user.getId());
        return new AuthResponse(
                accessToken,
                refreshToken,
                jwtService.getAccessExpirationMs(),
                userMapper.toSummaryDto(user)
        );
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
