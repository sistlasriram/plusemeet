package com.pulsemeet.service;

import com.pulsemeet.dto.user.PresenceDto;
import com.pulsemeet.model.Chat;
import com.pulsemeet.model.ChatRole;
import com.pulsemeet.model.PresenceStatus;
import com.pulsemeet.repository.ChatRepository;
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
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PresenceServiceTest {

    @Mock private StringRedisTemplate redisTemplate;
    @Mock private ValueOperations<String, String> valueOps;
    @Mock private ChatRepository chatRepository;
    @Mock private RedisMessageRelay redisMessageRelay;

    private PresenceService presenceService;

    @BeforeEach
    void setUp() {
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        presenceService = new PresenceService(redisTemplate, chatRepository, redisMessageRelay);
    }

    @Test
    void updatePresence_setsRedisTtlAndBroadcastsToChatPeers() {
        Chat chat = new Chat();
        chat.setMembers(List.of(
                new Chat.ChatMember("u1", ChatRole.MEMBER, Instant.now()),
                new Chat.ChatMember("u2", ChatRole.MEMBER, Instant.now())
        ));
        when(chatRepository.findAllByMemberUserIdOrderByUpdatedAtDesc("u1")).thenReturn(List.of(chat));

        PresenceDto dto = presenceService.updatePresence("u1", PresenceStatus.ONLINE);

        assertThat(dto.status()).isEqualTo(PresenceStatus.ONLINE);
        verify(valueOps).set(eq("presence:u1"), eq("ONLINE"), any(Duration.class));
        verify(valueOps).set(eq("lastseen:u1"), anyString(), any(Duration.class));
        verify(redisMessageRelay).publishEvent(any());
    }

    @Test
    void getPresences_returnsOfflineWithLastSeenWhenPresenceKeyExpired() {
        when(valueOps.multiGet(List.of("presence:u1", "presence:u2")))
                .thenReturn(Arrays.asList("ONLINE", null));
        when(valueOps.multiGet(List.of("lastseen:u1", "lastseen:u2")))
                .thenReturn(Arrays.asList("2026-12-10T10:00:00Z", "2026-12-10T09:00:00Z"));

        Map<String, PresenceDto> map = presenceService.getPresences(List.of("u1", "u2"));

        assertThat(map.get("u1").status()).isEqualTo(PresenceStatus.ONLINE);
        assertThat(map.get("u2").status()).isEqualTo(PresenceStatus.OFFLINE);
        assertThat(map.get("u2").lastSeen()).isEqualTo(Instant.parse("2026-12-10T09:00:00Z"));
    }
}
