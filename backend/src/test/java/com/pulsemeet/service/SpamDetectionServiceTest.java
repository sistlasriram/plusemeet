package com.pulsemeet.service;

import com.pulsemeet.exception.BadRequestException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SpamDetectionServiceTest {

    @Mock private StringRedisTemplate redisTemplate;
    @Mock private ValueOperations<String, String> valueOps;

    private SpamDetectionService spamDetectionService;

    @BeforeEach
    void setUp() {
        spamDetectionService = new SpamDetectionService(redisTemplate);
    }

    @Test
    void validateMessage_rejectsLinkFloodingOverFiveLinks() {
        String flood = "https://a.com https://b.com https://c.com https://d.com https://e.com https://f.com";
        assertThatThrownBy(() -> spamDetectionService.validateMessage("u1", flood, false))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("too many links");
        verifyNoInteractions(redisTemplate);
    }

    @Test
    void validateMessage_rejectsRepeatedIdenticalMessages() {
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.increment(anyString())).thenReturn(1L, 5L);

        assertThatCode(() -> spamDetectionService.validateMessage("u1", "Buy now!", false))
                .doesNotThrowAnyException();
        verify(redisTemplate).expire(anyString(), eq(Duration.ofSeconds(15)));

        assertThatThrownBy(() -> spamDetectionService.validateMessage("u1", "Buy now!", false))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Duplicate spam");
    }

    @Test
    void validateMessage_skipsChecksForEncryptedCiphertext() {
        spamDetectionService.validateMessage("u1", "https://a.com https://b.com https://c.com https://d.com https://e.com https://f.com", true);
        verifyNoInteractions(redisTemplate);
    }
}
