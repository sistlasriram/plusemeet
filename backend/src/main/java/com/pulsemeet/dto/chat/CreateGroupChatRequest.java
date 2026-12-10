package com.pulsemeet.dto.chat;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

public record CreateGroupChatRequest(
        @NotBlank(message = "Group name is required")
        @Size(min = 2, max = 80, message = "Group name must be between 2 and 80 characters")
        String name,

        @Size(max = 500, message = "Avatar URL must be at most 500 characters")
        String avatar,

        @NotEmpty(message = "At least one member is required")
        @Size(max = 100, message = "Cannot add more than 100 initial members")
        List<String> memberIds
) {}
