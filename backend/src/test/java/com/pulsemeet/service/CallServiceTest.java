package com.pulsemeet.service;

import com.pulsemeet.dto.rtc.CallRecordDto;
import com.pulsemeet.dto.rtc.CallSignalPayload;
import com.pulsemeet.exception.ForbiddenException;
import com.pulsemeet.mapper.UserMapper;
import com.pulsemeet.model.*;
import com.pulsemeet.repository.CallRecordRepository;
import com.pulsemeet.repository.UserRepository;
import com.pulsemeet.websocket.RedisMessageRelay;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CallServiceTest {

    @Mock private CallRecordRepository callRecordRepository;
    @Mock private UserRepository userRepository;
    @Mock private UserService userService;
    @Mock private PresenceService presenceService;
    @Mock private RedisMessageRelay redisMessageRelay;

    private CallService callService;

    @BeforeEach
    void setUp() {
        callService = new CallService(
                callRecordRepository, userRepository, userService, new UserMapper(), presenceService, redisMessageRelay);
    }

    @Test
    void ringAcceptAndHangup_tracksCallLifecycleAndPresence() {
        User alice = user("u1", "Alice");
        User bob = user("u2", "Bob");

        when(userService.getUserEntityById("u1")).thenReturn(alice);
        when(userService.getUserEntityById("u2")).thenReturn(bob);
        when(callRecordRepository.save(any(CallRecord.class))).thenAnswer(inv -> {
            CallRecord r = inv.getArgument(0);
            if (r.getId() == null) r.setId("call-1");
            return r;
        });

        CallRecordDto ringing = callService.handleSignal("u1", new CallSignalPayload(
                null, "u2", "chat-1", "RING", CallType.VIDEO, null));
        assertThat(ringing.status()).isEqualTo(CallStatus.RINGING);
        verify(presenceService).updatePresence("u1", PresenceStatus.IN_CALL);

        CallRecord existing = new CallRecord();
        existing.setId("call-1");
        existing.setCallerId("u1");
        existing.setCalleeId("u2");
        existing.setStatus(CallStatus.RINGING);
        existing.setStartedAt(Instant.now().minusSeconds(10));
        when(callRecordRepository.findById("call-1")).thenReturn(Optional.of(existing));

        CallRecordDto active = callService.handleSignal("u2", new CallSignalPayload(
                "call-1", "u1", "chat-1", "ACCEPT", CallType.VIDEO, null));
        assertThat(active.status()).isEqualTo(CallStatus.ACTIVE);

        CallRecordDto ended = callService.handleSignal("u1", new CallSignalPayload(
                "call-1", "u2", "chat-1", "HANGUP", CallType.VIDEO, null));
        assertThat(ended.status()).isEqualTo(CallStatus.ENDED);
        verify(redisMessageRelay, times(3)).publishEvent(any());
    }

    @Test
    void handleSignal_rejectsBlockedUser() {
        User alice = user("u1", "Alice");
        alice.setBlockedUserIds(Set.of("u2"));
        User bob = user("u2", "Bob");

        when(userService.getUserEntityById("u1")).thenReturn(alice);
        when(userService.getUserEntityById("u2")).thenReturn(bob);

        assertThatThrownBy(() -> callService.handleSignal("u1", new CallSignalPayload(
                null, "u2", null, "RING", CallType.AUDIO, null)))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void getCallHistory_mapsPeers() {
        CallRecord rec = new CallRecord();
        rec.setId("call-1");
        rec.setCallerId("u1");
        rec.setCalleeId("u2");
        rec.setStatus(CallStatus.ENDED);

        when(callRecordRepository.findByParticipantOrderByStartedAtDesc(eq("u1"), any()))
                .thenReturn(List.of(rec));
        when(userRepository.findAllById(any())).thenReturn(List.of(user("u2", "Bob")));

        List<CallRecordDto> history = callService.getCallHistory("u1", 10);
        assertThat(history).hasSize(1);
        assertThat(history.get(0).peer().name()).isEqualTo("Bob");
    }

    private User user(String id, String name) {
        User u = new User();
        u.setId(id);
        u.setName(name);
        u.setEmail(name.toLowerCase() + "@example.com");
        return u;
    }
}
