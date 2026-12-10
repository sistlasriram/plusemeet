package com.pulsemeet.websocket;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.pulsemeet.dto.chat.MessageDto;
import com.pulsemeet.model.MessageType;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.connection.DefaultMessage;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.messaging.simp.SimpMessagingTemplate;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Verifies stateless horizontal WebSocket fan-out across two backend node relays
 * connected via Redis Pub/Sub (sticky-free multi-node delivery proof).
 */
class HorizontalScalingRelayTest {

    @Test
    void nodeAPublishesToRedisAndNodeBDeliversToLocalWebSocketSubscribers() {
        ObjectMapper objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());

        StringRedisTemplate nodeARedis = mock(StringRedisTemplate.class);
        SimpMessagingTemplate nodeATemplate = mock(SimpMessagingTemplate.class);
        RedisMessageRelay nodeARelay = new RedisMessageRelay(nodeARedis, nodeATemplate, objectMapper);

        StringRedisTemplate nodeBRedis = mock(StringRedisTemplate.class);
        SimpMessagingTemplate nodeBTemplate = mock(SimpMessagingTemplate.class);
        RedisMessageRelay nodeBRelay = new RedisMessageRelay(nodeBRedis, nodeBTemplate, objectMapper);

        MessageDto msg = new MessageDto("m1", "c1", "u1", "Alice", null, null,
                MessageType.TEXT, "Cross-node hello", List.of(), null, false, null, null,
                null, null, null, List.of(), List.of(), Set.of("u1"), Set.of("u1"),
                null, false, Instant.now());
        RedisChatEvent event = new RedisChatEvent(msg, WsEvent.of(WsEventType.MESSAGE_CREATED, "c1", msg), List.of("u1", "u2"));

        // Node A publishes event to Redis Pub/Sub
        nodeARelay.publishEvent(event);

        ArgumentCaptor<String> payloadCaptor = ArgumentCaptor.forClass(String.class);
        verify(nodeARedis).convertAndSend(eq(RedisMessageRelay.CHAT_MESSAGES_CHANNEL), payloadCaptor.capture());

        // Simulate Redis delivering the published payload to Node B's MessageListener
        byte[] channel = RedisMessageRelay.CHAT_MESSAGES_CHANNEL.getBytes(StandardCharsets.UTF_8);
        byte[] body = payloadCaptor.getValue().getBytes(StandardCharsets.UTF_8);
        nodeBRelay.onMessage(new DefaultMessage(channel, body), null);

        // Node B fans out the event to users connected to Node B without sticky sessions
        verify(nodeBTemplate).convertAndSendToUser("u1", "/queue/messages", msg);
        verify(nodeBTemplate).convertAndSendToUser("u2", "/queue/messages", msg);
        verify(nodeBTemplate, times(2)).convertAndSendToUser(anyString(), eq("/queue/events"), any(WsEvent.class));
        assertThat(payloadCaptor.getValue()).contains("Cross-node hello");
    }
}
