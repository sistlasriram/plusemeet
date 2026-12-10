package com.pulsemeet.dto.chat;

import jakarta.validation.constraints.NotBlank;

public record PollVoteRequest(
        @NotBlank(message = "Option ID is required")
        String optionId
) {}
