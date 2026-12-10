package com.pulsemeet.dto.chat;

import com.pulsemeet.model.MessageType;

public record ReplySnapshotDto(
        String id,
        String senderId,
        String senderName,
        MessageType type,
        String contentPreview,
        boolean deletedForEveryone
) {}
