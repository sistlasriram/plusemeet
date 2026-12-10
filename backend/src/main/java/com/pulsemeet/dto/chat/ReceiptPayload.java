package com.pulsemeet.dto.chat;

import jakarta.validation.constraints.NotBlank;

public record ReceiptPayload(
        @NotBlank(message = "Chat ID is required")
        String chatId,
        @NotBlank(message = "Message ID is required")
        String messageId
) {}
