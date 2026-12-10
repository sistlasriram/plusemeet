package com.pulsemeet.dto.user;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record E2eeBackupRequest(
        @NotBlank(message = "Encrypted key backup is required")
        @Size(max = 8000, message = "Encrypted key backup is too large")
        String encryptedBackup,

        @NotBlank(message = "Public key JWK is required")
        @Size(max = 2000, message = "Public key JWK is too long")
        String publicKeyJwk
) {}
