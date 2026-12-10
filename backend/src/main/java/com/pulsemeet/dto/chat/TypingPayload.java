package com.pulsemeet.dto.chat;

import jakarta.validation.constraints.NotBlank;

public record TypingPayload(
        @NotBlank(message = "Chat ID is required")
        String chatId,
        boolean typing
) {}
