package com.pulsemeet.service;

import com.pulsemeet.model.Chat;
import com.pulsemeet.model.ChatRole;
import com.pulsemeet.model.User;
import com.pulsemeet.websocket.RedisMessageRelay;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TypingServiceTest {

    @Mock private StringRedisTemplate redisTemplate;
    @Mock private ValueOperations<String, String> valueOps;
    @Mock private ChatService chatService;
    @Mock private UserService userService;
    @Mock private RedisMessageRelay redisMessageRelay;

    private TypingService typingService;

    @BeforeEach
    void setUp() {
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        typingService = new TypingService(redisTemplate, chatService, userService, redisMessageRelay);
    }

    @Test
    void updateTyping_setsAndDeletesRedisKeyAndBroadcastsToOthers() {
        Chat chat = new Chat();
        chat.setId("chat-1");
        chat.setMembers(List.of(
                new Chat.ChatMember("u1", ChatRole.MEMBER, Instant.now()),
                new Chat.ChatMember("u2", ChatRole.MEMBER, Instant.now())
        ));
        User u1 = new User();
        u1.setId("u1");
        u1.setName("Alice");

        when(chatService.requireMembership("chat-1", "u1")).thenReturn(chat);
        when(userService.getUserEntityById("u1")).thenReturn(u1);

        typingService.updateTyping("chat-1", "u1", true);
        verify(valueOps).set(eq("typing:chat-1:u1"), eq("1"), any(Duration.class));
        verify(redisMessageRelay).publishEvent(any());

        typingService.updateTyping("chat-1", "u1", false);
        verify(redisTemplate).delete("typing:chat-1:u1");
    }
}
