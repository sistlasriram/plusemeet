package com.pulsemeet.dto.chat;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

public record ForwardMessageRequest(
        @NotEmpty(message = "Target chat IDs are required")
        @Size(max = 20, message = "Cannot forward to more than 20 chats at once")
        List<String> targetChatIds
) {}
