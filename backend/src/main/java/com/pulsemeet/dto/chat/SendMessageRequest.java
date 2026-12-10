package com.pulsemeet.dto.chat;

import com.pulsemeet.dto.media.AttachmentDto;
import com.pulsemeet.model.MessageType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

public record SendMessageRequest(
        @NotBlank(message = "Chat ID is required")
        String chatId,

        @Size(max = 8000, message = "Message content is too long")
        String content,

        MessageType type,

        @Size(max = 64, message = "Client message ID is too long")
        String clientMessageId,

        String replyToId,

        @Size(max = 50, message = "Too many mentions")
        List<String> mentions,

        @Size(max = 10, message = "Too many attachments")
        List<@Valid AttachmentDto> attachments,

        boolean encrypted,

        @Size(max = 128, message = "Encryption IV is too long")
        String encryptionIv
) {}
