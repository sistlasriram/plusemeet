package com.pulsemeet.dto.user;

import java.time.Instant;
import java.util.Set;

public record UserSummaryDto(
        String id,
        String name,
        String email,
        String avatarUrl,
        String about,
        boolean emailVerified,
        Set<String> roles,
        Set<String> blockedUserIds,
        String publicKeyJwk,
        boolean hasE2eeKeyBackup,
        Instant createdAt
) {}
