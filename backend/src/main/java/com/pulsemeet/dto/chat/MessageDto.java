package com.pulsemeet.dto.chat;

import com.pulsemeet.dto.media.AttachmentDto;
import com.pulsemeet.dto.media.LinkPreviewDto;
import com.pulsemeet.model.MessageType;

import java.time.Instant;
import java.util.List;
import java.util.Set;

public record MessageDto(
        String id,
        String chatId,
        String senderId,
        String senderName,
        String senderAvatarUrl,
        String clientMessageId,
        MessageType type,
        String content,
        List<AttachmentDto> attachments,
        LinkPreviewDto linkPreview,
        boolean encrypted,
        String encryptionIv,
        String pollId,
        String replyToId,
        ReplySnapshotDto replyTo,
        String forwardedFrom,
        List<String> mentions,
        List<ReactionDto> reactions,
        Set<String> deliveredTo,
        Set<String> seenBy,
        Instant editedAt,
        boolean deletedForEveryone,
        Instant createdAt
) {}
