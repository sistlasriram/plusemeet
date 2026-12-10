package com.pulsemeet.dto.chat;

import com.pulsemeet.model.ChatRole;
import jakarta.validation.constraints.NotNull;

public record UpdateMemberRoleRequest(
        @NotNull(message = "Role is required")
        ChatRole role
) {}
