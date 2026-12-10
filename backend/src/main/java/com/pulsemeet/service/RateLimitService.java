package com.pulsemeet.service;

import com.pulsemeet.exception.TooManyRequestsException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Redis-backed atomic token bucket rate limiter.
 */
@Service
public class RateLimitService {

    private static final DefaultRedisScript<Long> TOKEN_BUCKET_SCRIPT = new DefaultRedisScript<>("""
            local key = KEYS[1]
            local capacity = tonumber(ARGV[1])
            local refillPerMs = tonumber(ARGV[2])
            local nowMs = tonumber(ARGV[3])
            local ttlSec = tonumber(ARGV[4])

            local data = redis.call('HMGET', key, 'tokens', 'ts')
            local tokens = tonumber(data[1])
            local lastTs = tonumber(data[2])

            if not tokens or not lastTs then
                tokens = capacity
                lastTs = nowMs
            else
                local elapsed = math.max(0, nowMs - lastTs)
                tokens = math.min(capacity, tokens + (elapsed * refillPerMs))
                lastTs = nowMs
            end

            if tokens < 1 then
                redis.call('HMSET', key, 'tokens', tokens, 'ts', lastTs)
                redis.call('EXPIRE', key, ttlSec)
                return 0
            end

            tokens = tokens - 1
            redis.call('HMSET', key, 'tokens', tokens, 'ts', lastTs)
            redis.call('EXPIRE', key, ttlSec)
            return 1
            """, Long.class);

    private final StringRedisTemplate redisTemplate;
    private final boolean enabled;

    public RateLimitService(
            StringRedisTemplate redisTemplate,
            @Value("${app.rate-limit.enabled:true}") boolean enabled
    ) {
        this.redisTemplate = redisTemplate;
        this.enabled = enabled;
    }

    public void checkLimit(String bucket, String subjectKey, int capacity, int windowSeconds) {
        if (!enabled || subjectKey == null || subjectKey.isBlank()) {
            return;
        }
        String key = "rl:" + bucket + ":" + subjectKey;
        double refillPerMs = (double) capacity / (windowSeconds * 1000.0);
        long nowMs = System.currentTimeMillis();

        Long allowed = redisTemplate.execute(
                TOKEN_BUCKET_SCRIPT,
                List.of(key),
                String.valueOf(capacity),
                String.valueOf(refillPerMs),
                String.valueOf(nowMs),
                String.valueOf(Math.max(windowSeconds * 2, 60))
        );

        if (allowed != null && allowed == 0L) {
            throw new TooManyRequestsException("RATE_LIMIT_EXCEEDED",
                    "Too many requests. Please slow down and try again shortly.");
        }
    }
}
