package com.pulsemeet.dto.user;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record E2eeKeyRequest(
        @NotBlank(message = "Public key JWK is required")
        @Size(max = 2000, message = "Public key JWK is too long")
        String publicKeyJwk
) {}
