package com.pulsemeet.dto.chat;

import com.pulsemeet.dto.user.UserSummaryDto;
import com.pulsemeet.model.ChatRole;

import java.time.Instant;

public record ChatMemberDto(
        String userId,
        ChatRole role,
        Instant joinedAt,
        String lastReadMessageId,
        boolean muted,
        UserSummaryDto user
) {}
