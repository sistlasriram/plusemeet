package com.pulsemeet.dto.chat;

import com.pulsemeet.model.MessageType;

import java.time.Instant;

public record LastMessageSnapshotDto(
        String messageId,
        String senderId,
        String senderName,
        MessageType type,
        String contentPreview,
        Instant createdAt
) {}
