package com.pulsemeet.service;

import com.pulsemeet.exception.BadRequestException;
import com.pulsemeet.security.TokenHashUtil;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class SpamDetectionService {

    private static final Pattern LINK_PATTERN = Pattern.compile("https?://[^\\s<>\"]+");
    private static final int MAX_LINKS_PER_MESSAGE = 5;
    private static final int MAX_REPEAT_COUNT = 4;
    private static final Duration REPEAT_WINDOW = Duration.ofSeconds(15);

    private final StringRedisTemplate redisTemplate;

    public SpamDetectionService(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    public void validateMessage(String userId, String content, boolean encrypted) {
        if (encrypted || content == null || content.isBlank()) {
            return;
        }

        Matcher matcher = LINK_PATTERN.matcher(content);
        int linkCount = 0;
        while (matcher.find()) {
            linkCount++;
            if (linkCount > MAX_LINKS_PER_MESSAGE) {
                throw new BadRequestException("SPAM_LINK_FLOOD",
                        "Message rejected: too many links in a single message");
            }
        }

        String digest = TokenHashUtil.sha256Hex(content.trim().toLowerCase());
        String key = "spam:repeat:" + userId + ":" + digest;
        Long count = redisTemplate.opsForValue().increment(key);
        if (count != null && count == 1L) {
            redisTemplate.expire(key, REPEAT_WINDOW);
        }
        if (count != null && count > MAX_REPEAT_COUNT) {
            throw new BadRequestException("SPAM_REPEAT_DETECTED",
                    "Duplicate spam message detected. Please wait before resending.");
        }
    }
}
