package com.pulsemeet.dto.ai;

import jakarta.validation.constraints.NotBlank;

public record AiSummarizeRequest(
        @NotBlank(message = "Chat ID is required")
        String chatId,
        int messageLimit
) {}
