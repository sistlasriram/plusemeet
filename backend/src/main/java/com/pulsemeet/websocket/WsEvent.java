package com.pulsemeet.websocket;

import java.time.Instant;
import java.util.Map;

public record WsEvent(
        WsEventType type,
        String chatId,
        Object payload,
        Instant timestamp
) {
    public static WsEvent of(WsEventType type, String chatId, Object payload) {
        return new WsEvent(type, chatId, payload, Instant.now());
    }

    public static WsEvent of(WsEventType type, String chatId, Map<String, Object> payload) {
        return new WsEvent(type, chatId, payload, Instant.now());
    }
}
