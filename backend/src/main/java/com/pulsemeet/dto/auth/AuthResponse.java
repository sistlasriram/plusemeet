package com.pulsemeet.dto.auth;

import com.pulsemeet.dto.user.UserSummaryDto;

public record AuthResponse(
        String accessToken,
        String refreshToken,
        long expiresInMs,
        UserSummaryDto user
) {}
