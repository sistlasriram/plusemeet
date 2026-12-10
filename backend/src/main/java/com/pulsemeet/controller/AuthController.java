package com.pulsemeet.controller;

import com.pulsemeet.dto.auth.*;
import com.pulsemeet.service.AuthService;
import com.pulsemeet.service.RateLimitService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final RateLimitService rateLimitService;
    private final boolean googleEnabled;

    public AuthController(
            AuthService authService,
            RateLimitService rateLimitService,
            @Value("${spring.security.oauth2.client.registration.google.client-id:}") String googleClientId
    ) {
        this.authService = authService;
        this.rateLimitService = rateLimitService;
        this.googleEnabled = googleClientId != null
                && !googleClientId.isBlank()
                && !"disabled-in-local-dev".equals(googleClientId);
    }

    @GetMapping("/providers")
    public ResponseEntity<Map<String, Boolean>> providers() {
        return ResponseEntity.ok(Map.of("google", googleEnabled));
    }

    @PostMapping("/register")
    public ResponseEntity<MessageResponse> register(
            @Valid @RequestBody RegisterRequest request,
            HttpServletRequest servletReq
    ) {
        rateLimitService.checkLimit("otp", servletReq.getRemoteAddr() + ":" + request.email().toLowerCase(), 5, 300);
        return ResponseEntity.status(HttpStatus.CREATED).body(authService.register(request));
    }

    @PostMapping("/verify-otp")
    public ResponseEntity<AuthResponse> verifyOtp(
            @Valid @RequestBody VerifyOtpRequest request,
            HttpServletRequest servletReq
    ) {
        rateLimitService.checkLimit("otp_verify", servletReq.getRemoteAddr() + ":" + request.email().toLowerCase(), 10, 300);
        return ResponseEntity.ok(authService.verifyOtp(request));
    }

    @PostMapping("/resend-otp")
    public ResponseEntity<MessageResponse> resendOtp(
            @Valid @RequestBody ResendOtpRequest request,
            HttpServletRequest servletReq
    ) {
        rateLimitService.checkLimit("otp", servletReq.getRemoteAddr() + ":" + request.email().toLowerCase(), 5, 300);
        return ResponseEntity.ok(authService.resendOtp(request));
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(
            @Valid @RequestBody LoginRequest request,
            HttpServletRequest servletReq
    ) {
        rateLimitService.checkLimit("login", servletReq.getRemoteAddr() + ":" + request.email().toLowerCase(), 10, 60);
        return ResponseEntity.ok(authService.login(request));
    }

    @PostMapping("/refresh")
    public ResponseEntity<AuthResponse> refresh(@Valid @RequestBody RefreshTokenRequest request) {
        return ResponseEntity.ok(authService.refresh(request));
    }

    @PostMapping("/logout")
    public ResponseEntity<MessageResponse> logout(@Valid @RequestBody RefreshTokenRequest request) {
        authService.logout(request.refreshToken());
        return ResponseEntity.ok(new MessageResponse("Logged out successfully"));
    }
}
