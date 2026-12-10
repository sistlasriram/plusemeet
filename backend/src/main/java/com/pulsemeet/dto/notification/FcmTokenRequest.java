package com.pulsemeet.dto.notification;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record FcmTokenRequest(
        @NotBlank(message = "FCM token is required")
        @Size(max = 512, message = "FCM token is too long")
        String token
) {}
