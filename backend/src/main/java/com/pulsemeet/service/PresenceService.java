package com.pulsemeet.service;

import com.pulsemeet.dto.user.PresenceDto;
import com.pulsemeet.model.Chat;
import com.pulsemeet.model.PresenceStatus;
import com.pulsemeet.repository.ChatRepository;
import com.pulsemeet.websocket.RedisChatEvent;
import com.pulsemeet.websocket.RedisMessageRelay;
import com.pulsemeet.websocket.WsEvent;
import com.pulsemeet.websocket.WsEventType;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class PresenceService {

    private static final String PRESENCE_KEY_PREFIX = "presence:";
    private static final String LAST_SEEN_KEY_PREFIX = "lastseen:";
    private static final Duration PRESENCE_TTL = Duration.ofSeconds(45);
    private static final Duration LAST_SEEN_TTL = Duration.ofDays(30);

    private final StringRedisTemplate redisTemplate;
    private final ChatRepository chatRepository;
    private final RedisMessageRelay redisMessageRelay;

    public PresenceService(
            StringRedisTemplate redisTemplate,
            ChatRepository chatRepository,
            RedisMessageRelay redisMessageRelay
    ) {
        this.redisTemplate = redisTemplate;
        this.chatRepository = chatRepository;
        this.redisMessageRelay = redisMessageRelay;
    }

    public PresenceDto updatePresence(String userId, PresenceStatus status) {
        PresenceStatus effectiveStatus = status != null ? status : PresenceStatus.ONLINE;
        Instant now = Instant.now();

        String presenceKey = PRESENCE_KEY_PREFIX + userId;
        String lastSeenKey = LAST_SEEN_KEY_PREFIX + userId;

        if (effectiveStatus == PresenceStatus.OFFLINE) {
            redisTemplate.delete(presenceKey);
        } else {
            redisTemplate.opsForValue().set(presenceKey, effectiveStatus.name(), PRESENCE_TTL);
        }
        redisTemplate.opsForValue().set(lastSeenKey, now.toString(), LAST_SEEN_TTL);

        PresenceDto dto = new PresenceDto(userId, effectiveStatus, now);
        broadcastPresenceToPeers(userId, dto);
        return dto;
    }

    public Map<String, PresenceDto> getPresences(Collection<String> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Map.of();
        }
        List<String> ids = new ArrayList<>(new LinkedHashSet<>(userIds));
        List<String> presenceKeys = ids.stream().map(id -> PRESENCE_KEY_PREFIX + id).toList();
        List<String> lastSeenKeys = ids.stream().map(id -> LAST_SEEN_KEY_PREFIX + id).toList();

        List<String> statuses = redisTemplate.opsForValue().multiGet(presenceKeys);
        List<String> lastSeens = redisTemplate.opsForValue().multiGet(lastSeenKeys);

        Map<String, PresenceDto> result = new LinkedHashMap<>();
        for (int i = 0; i < ids.size(); i++) {
            String uid = ids.get(i);
            String rawStatus = statuses != null && i < statuses.size() ? statuses.get(i) : null;
            String rawLastSeen = lastSeens != null && i < lastSeens.size() ? lastSeens.get(i) : null;

            PresenceStatus status = PresenceStatus.OFFLINE;
            if (rawStatus != null) {
                try {
                    status = PresenceStatus.valueOf(rawStatus);
                } catch (IllegalArgumentException ignored) {
                    status = PresenceStatus.ONLINE;
                }
            }

            Instant lastSeen = null;
            if (rawLastSeen != null) {
                try {
                    lastSeen = Instant.parse(rawLastSeen);
                } catch (Exception ignored) {
                    lastSeen = null;
                }
            }
            result.put(uid, new PresenceDto(uid, status, lastSeen));
        }
        return result;
    }

    private void broadcastPresenceToPeers(String userId, PresenceDto dto) {
        List<Chat> chats = chatRepository.findAllByMemberUserIdOrderByUpdatedAtDesc(userId);
        Set<String> peerIds = chats.stream()
                .flatMap(c -> c.getMembers().stream())
                .map(Chat.ChatMember::getUserId)
                .collect(Collectors.toSet());
        peerIds.add(userId);

        if (!peerIds.isEmpty()) {
            redisMessageRelay.publishEvent(new RedisChatEvent(
                    WsEvent.of(WsEventType.PRESENCE, null, dto),
                    new ArrayList<>(peerIds)
            ));
        }
    }
}
