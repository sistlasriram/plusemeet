package com.pulsemeet.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UnreadCounterServiceTest {

    @Mock private StringRedisTemplate redisTemplate;
    @Mock private HashOperations<String, Object, Object> hashOps;

    private UnreadCounterService unreadCounterService;

    @BeforeEach
    void setUp() {
        when(redisTemplate.opsForHash()).thenReturn(hashOps);
        unreadCounterService = new UnreadCounterService(redisTemplate);
    }

    @Test
    void incrementResetAndGetAll_manageRedisHashCounters() {
        unreadCounterService.increment("u1", "chat-1");
        verify(hashOps).increment("unread:u1", "chat-1", 1L);

        unreadCounterService.reset("u1", "chat-1");
        verify(hashOps).delete("unread:u1", "chat-1");

        when(hashOps.entries("unread:u1")).thenReturn(Map.of("chat-2", "4"));
        Map<String, Long> counts = unreadCounterService.getAllForUser("u1");
        assertThat(counts).containsEntry("chat-2", 4L);
    }
}
