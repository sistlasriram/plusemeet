package com.pulsemeet.dto.chat;

import jakarta.validation.constraints.Size;

public record UpdateGroupChatRequest(
        @Size(min = 2, max = 80, message = "Group name must be between 2 and 80 characters")
        String name,

        @Size(max = 500, message = "Avatar URL must be at most 500 characters")
        String avatar
) {}
