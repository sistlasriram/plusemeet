package com.pulsemeet.websocket;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.connection.Message;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;

import java.io.IOException;

@Component
public class RedisMessageRelay implements MessageListener {

    public static final String CHAT_MESSAGES_CHANNEL = "pulsemeet:chat:messages";
    private static final Logger log = LoggerFactory.getLogger(RedisMessageRelay.class);

    private final StringRedisTemplate redisTemplate;
    private final SimpMessagingTemplate messagingTemplate;
    private final ObjectMapper objectMapper;

    public RedisMessageRelay(
            StringRedisTemplate redisTemplate,
            SimpMessagingTemplate messagingTemplate,
            ObjectMapper objectMapper
    ) {
        this.redisTemplate = redisTemplate;
        this.messagingTemplate = messagingTemplate;
        this.objectMapper = objectMapper;
    }

    public void publish(RedisChatEvent event) {
        publishEvent(event);
    }

    public void publishEvent(RedisChatEvent event) {
        try {
            String payload = objectMapper.writeValueAsString(event);
            redisTemplate.convertAndSend(CHAT_MESSAGES_CHANNEL, payload);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to serialize chat event for Redis Pub/Sub", e);
        }
    }

    @Override
    public void onMessage(Message message, byte[] pattern) {
        try {
            RedisChatEvent chatEvent = objectMapper.readValue(message.getBody(), RedisChatEvent.class);
            if (chatEvent.recipientUserIds() == null) {
                return;
            }
            for (String userId : chatEvent.recipientUserIds()) {
                if (chatEvent.message() != null) {
                    messagingTemplate.convertAndSendToUser(userId, "/queue/messages", chatEvent.message());
                }
                if (chatEvent.event() != null) {
                    messagingTemplate.convertAndSendToUser(userId, "/queue/events", chatEvent.event());
                }
            }
        } catch (IOException e) {
            log.error("Failed to deserialize Redis Pub/Sub chat event", e);
        }
    }
}
