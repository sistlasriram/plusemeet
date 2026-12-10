package com.pulsemeet.service;

import com.pulsemeet.exception.TooManyRequestsException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RateLimitServiceTest {

    @Mock private StringRedisTemplate redisTemplate;

    @Test
    void checkLimit_allowsRequestWhenTokenBucketReturnsOne() {
        RateLimitService service = new RateLimitService(redisTemplate, true);
        when(redisTemplate.execute(any(RedisScript.class), anyList(), any(), any(), any(), any())).thenReturn(1L);

        assertThatCode(() -> service.checkLimit("login", "127.0.0.1", 10, 60))
                .doesNotThrowAnyException();
        verify(redisTemplate).execute(any(RedisScript.class), eq(java.util.List.of("rl:login:127.0.0.1")),
                eq("10"), any(), any(), eq("120"));
    }

    @Test
    void checkLimit_throwsTooManyRequestsWhenBucketExhausted() {
        RateLimitService service = new RateLimitService(redisTemplate, true);
        when(redisTemplate.execute(any(RedisScript.class), anyList(), any(), any(), any(), any())).thenReturn(0L);

        assertThatThrownBy(() -> service.checkLimit("otp", "user@test.com", 5, 60))
                .isInstanceOf(TooManyRequestsException.class);
    }

    @Test
    void checkLimit_skipsRedisWhenDisabledOrBlankSubject() {
        RateLimitService disabled = new RateLimitService(redisTemplate, false);
        disabled.checkLimit("login", "127.0.0.1", 1, 60);

        RateLimitService enabled = new RateLimitService(redisTemplate, true);
        enabled.checkLimit("login", "  ", 1, 60);

        verifyNoInteractions(redisTemplate);
    }
}
