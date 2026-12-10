package com.pulsemeet.service;

import com.pulsemeet.dto.rtc.CallRecordDto;
import com.pulsemeet.dto.rtc.CallSignalPayload;
import com.pulsemeet.exception.BadRequestException;
import com.pulsemeet.exception.ForbiddenException;
import com.pulsemeet.mapper.UserMapper;
import com.pulsemeet.model.*;
import com.pulsemeet.repository.CallRecordRepository;
import com.pulsemeet.repository.UserRepository;
import com.pulsemeet.websocket.RedisChatEvent;
import com.pulsemeet.websocket.RedisMessageRelay;
import com.pulsemeet.websocket.WsEvent;
import com.pulsemeet.websocket.WsEventType;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class CallService {

    private final CallRecordRepository callRecordRepository;
    private final UserRepository userRepository;
    private final UserService userService;
    private final UserMapper userMapper;
    private final PresenceService presenceService;
    private final RedisMessageRelay redisMessageRelay;

    public CallService(
            CallRecordRepository callRecordRepository,
            UserRepository userRepository,
            UserService userService,
            UserMapper userMapper,
            PresenceService presenceService,
            RedisMessageRelay redisMessageRelay
    ) {
        this.callRecordRepository = callRecordRepository;
        this.userRepository = userRepository;
        this.userService = userService;
        this.userMapper = userMapper;
        this.presenceService = presenceService;
        this.redisMessageRelay = redisMessageRelay;
    }

    public CallRecordDto handleSignal(String senderId, CallSignalPayload payload) {
        if (senderId.equals(payload.targetUserId())) {
            throw new BadRequestException("SELF_CALL_NOT_ALLOWED", "Cannot call yourself");
        }
        User sender = userService.getUserEntityById(senderId);
        User target = userService.getUserEntityById(payload.targetUserId());

        if ((sender.getBlockedUserIds() != null && sender.getBlockedUserIds().contains(target.getId()))
                || (target.getBlockedUserIds() != null && target.getBlockedUserIds().contains(sender.getId()))) {
            throw new ForbiddenException("CALL_BLOCKED", "Cannot call a blocked user");
        }

        String sigType = payload.signalType().toUpperCase(Locale.ROOT);
        CallRecord record = null;

        if ("RING".equals(sigType)) {
            record = new CallRecord();
            record.setCallerId(senderId);
            record.setCalleeId(target.getId());
            record.setChatId(payload.chatId());
            record.setCallType(payload.callType() != null ? payload.callType() : CallType.VIDEO);
            record.setStatus(CallStatus.RINGING);
            record.setStartedAt(Instant.now());
            record = callRecordRepository.save(record);
            presenceService.updatePresence(senderId, PresenceStatus.IN_CALL);
        } else if (payload.callId() != null && !payload.callId().isBlank()) {
            record = callRecordRepository.findById(payload.callId()).orElse(null);
            if (record != null) {
                switch (sigType) {
                    case "ACCEPT" -> {
                        record.setStatus(CallStatus.ACTIVE);
                        record.setAnsweredAt(Instant.now());
                        record = callRecordRepository.save(record);
                        presenceService.updatePresence(senderId, PresenceStatus.IN_CALL);
                        presenceService.updatePresence(target.getId(), PresenceStatus.IN_CALL);
                    }
                    case "DECLINE" -> {
                        record.setStatus(CallStatus.DECLINED);
                        record.setEndedAt(Instant.now());
                        record = callRecordRepository.save(record);
                        presenceService.updatePresence(target.getId(), PresenceStatus.ONLINE);
                    }
                    case "HANGUP" -> {
                        Instant end = Instant.now();
                        if (record.getAnsweredAt() != null) {
                            record.setStatus(CallStatus.ENDED);
                            record.setDurationSeconds(Math.max(0,
                                    Duration.between(record.getAnsweredAt(), end).getSeconds()));
                        } else if (record.getStatus() == CallStatus.RINGING) {
                            record.setStatus(CallStatus.MISSED);
                        }
                        record.setEndedAt(end);
                        record = callRecordRepository.save(record);
                        presenceService.updatePresence(senderId, PresenceStatus.ONLINE);
                        presenceService.updatePresence(target.getId(), PresenceStatus.ONLINE);
                    }
                    default -> {
                        // OFFER / ANSWER / ICE pass-through
                    }
                }
            }
        }

        String callId = record != null ? record.getId() : payload.callId();
        Map<String, Object> eventPayload = new LinkedHashMap<>();
        eventPayload.put("callId", callId);
        eventPayload.put("fromUserId", senderId);
        eventPayload.put("fromName", sender.getName());
        eventPayload.put("fromAvatarUrl", sender.getAvatarUrl());
        eventPayload.put("chatId", payload.chatId());
        eventPayload.put("signalType", sigType);
        eventPayload.put("callType", payload.callType() != null ? payload.callType().name() : "VIDEO");
        eventPayload.put("data", payload.data() != null ? payload.data() : Map.of());

        redisMessageRelay.publishEvent(new RedisChatEvent(
                WsEvent.of(WsEventType.CALL_SIGNAL, payload.chatId(), eventPayload),
                List.of(target.getId())
        ));

        return record != null ? toDto(record, senderId, Map.of(target.getId(), target)) : null;
    }

    public List<CallRecordDto> getCallHistory(String userId, int limit) {
        int bounded = Math.min(Math.max(limit, 1), 100);
        List<CallRecord> records = callRecordRepository.findByParticipantOrderByStartedAtDesc(
                userId, PageRequest.of(0, bounded));
        if (records.isEmpty()) {
            return List.of();
        }
        Set<String> peerIds = records.stream()
                .map(r -> r.getCallerId().equals(userId) ? r.getCalleeId() : r.getCallerId())
                .collect(Collectors.toSet());
        Map<String, User> peerMap = userRepository.findAllById(peerIds).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));

        return records.stream()
                .map(r -> toDto(r, userId, peerMap))
                .toList();
    }

    private CallRecordDto toDto(CallRecord r, String viewerId, Map<String, User> userMap) {
        String peerId = r.getCallerId().equals(viewerId) ? r.getCalleeId() : r.getCallerId();
        return new CallRecordDto(
                r.getId(),
                r.getCallerId(),
                r.getCalleeId(),
                userMapper.toSummaryDto(userMap.get(peerId)),
                r.getChatId(),
                r.getCallType(),
                r.getStatus(),
                r.getStartedAt(),
                r.getAnsweredAt(),
                r.getEndedAt(),
                r.getDurationSeconds()
        );
    }
}
