package com.pulsemeet.dto.chat;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

public record AddGroupMembersRequest(
        @NotEmpty(message = "At least one member ID is required")
        @Size(max = 50, message = "Cannot add more than 50 members at once")
        List<String> memberIds
) {}
