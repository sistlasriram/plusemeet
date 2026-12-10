package com.pulsemeet.websocket;

import com.pulsemeet.dto.chat.MessageDto;

import java.util.List;

public record RedisChatEvent(
        MessageDto message,
        WsEvent event,
        List<String> recipientUserIds
) {
    public RedisChatEvent(MessageDto message, List<String> recipientUserIds) {
        this(message, null, recipientUserIds);
    }

    public RedisChatEvent(WsEvent event, List<String> recipientUserIds) {
        this(null, event, recipientUserIds);
    }
}
