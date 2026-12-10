package com.pulsemeet.service;

import com.pulsemeet.model.Chat;
import com.pulsemeet.model.User;
import com.pulsemeet.websocket.RedisChatEvent;
import com.pulsemeet.websocket.RedisMessageRelay;
import com.pulsemeet.websocket.WsEvent;
import com.pulsemeet.websocket.WsEventType;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.List;
import java.util.Map;

@Service
public class TypingService {

    private static final Duration TYPING_TTL = Duration.ofSeconds(5);

    private final StringRedisTemplate redisTemplate;
    private final ChatService chatService;
    private final UserService userService;
    private final RedisMessageRelay redisMessageRelay;

    public TypingService(
            StringRedisTemplate redisTemplate,
            ChatService chatService,
            UserService userService,
            RedisMessageRelay redisMessageRelay
    ) {
        this.redisTemplate = redisTemplate;
        this.chatService = chatService;
        this.userService = userService;
        this.redisMessageRelay = redisMessageRelay;
    }

    public void updateTyping(String chatId, String userId, boolean typing) {
        Chat chat = chatService.requireMembership(chatId, userId);
        User user = userService.getUserEntityById(userId);

        String key = "typing:" + chatId + ":" + userId;
        if (typing) {
            redisTemplate.opsForValue().set(key, "1", TYPING_TTL);
        } else {
            redisTemplate.delete(key);
        }

        List<String> recipientIds = chat.getMembers().stream()
                .map(Chat.ChatMember::getUserId)
                .filter(id -> !id.equals(userId))
                .toList();

        if (!recipientIds.isEmpty()) {
            redisMessageRelay.publishEvent(new RedisChatEvent(
                    WsEvent.of(WsEventType.TYPING, chatId, Map.of(
                            "chatId", chatId,
                            "userId", userId,
                            "userName", user.getName(),
                            "typing", typing
                    )),
                    recipientIds
            ));
        }
    }
}
