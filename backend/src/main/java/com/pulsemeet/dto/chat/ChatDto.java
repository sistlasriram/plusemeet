package com.pulsemeet.dto.chat;

import com.pulsemeet.model.ChatType;

import java.time.Instant;
import java.util.List;

public record ChatDto(
        String id,
        ChatType type,
        String name,
        String avatar,
        List<ChatMemberDto> members,
        List<String> pinnedMessageIds,
        long unreadCount,
        LastMessageSnapshotDto lastMessage,
        Instant updatedAt,
        Instant createdAt
) {}
