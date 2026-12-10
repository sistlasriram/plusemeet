package com.pulsemeet.dto.ai;

import jakarta.validation.constraints.NotBlank;

public record AiSmartReplyRequest(
        @NotBlank(message = "Chat ID is required")
        String chatId
) {}
