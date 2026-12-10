package com.pulsemeet.dto.user;

import java.time.Instant;

public record E2eeBackupDto(
        String encryptedBackup,
        String publicKeyJwk,
        Instant updatedAt
) {}
