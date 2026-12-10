package com.pulsemeet.service;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.Map;

@Service
public class UnreadCounterService {

    private static final String UNREAD_KEY_PREFIX = "unread:";

    private final StringRedisTemplate redisTemplate;

    public UnreadCounterService(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    public void increment(String userId, String chatId) {
        redisTemplate.opsForHash().increment(UNREAD_KEY_PREFIX + userId, chatId, 1L);
    }

    public void reset(String userId, String chatId) {
        redisTemplate.opsForHash().delete(UNREAD_KEY_PREFIX + userId, chatId);
    }

    public Map<String, Long> getAllForUser(String userId) {
        Map<Object, Object> raw = redisTemplate.opsForHash().entries(UNREAD_KEY_PREFIX + userId);
        Map<String, Long> counts = new HashMap<>();
        for (Map.Entry<Object, Object> entry : raw.entrySet()) {
            try {
                counts.put(String.valueOf(entry.getKey()), Long.parseLong(String.valueOf(entry.getValue())));
            } catch (NumberFormatException ignored) {
                // Skip malformed counter entries
            }
        }
        return counts;
    }
}
