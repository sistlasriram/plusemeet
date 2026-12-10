package com.pulsemeet.service;

import com.pulsemeet.dto.rtc.CreateMeetingRequest;
import com.pulsemeet.dto.rtc.MeetingDto;
import com.pulsemeet.dto.rtc.MeetingJoinResponse;
import com.pulsemeet.exception.ForbiddenException;
import com.pulsemeet.model.*;
import com.pulsemeet.repository.MeetingRepository;
import com.pulsemeet.security.InputSanitizer;
import com.pulsemeet.websocket.RedisMessageRelay;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MeetingServiceTest {

    @Mock private MeetingRepository meetingRepository;
    @Mock private UserService userService;
    @Mock private PresenceService presenceService;
    @Mock private CalendarInviteService calendarInviteService;
    @Mock private AuditLogService auditLogService;
    @Mock private RedisMessageRelay redisMessageRelay;

    private MeetingService meetingService;

    @BeforeEach
    void setUp() {
        IceServerService ice = new IceServerService("stun:stun.l.google.com:19302", "", "", 3600);
        LiveKitTokenService lk = new LiveKitTokenService(
                "ws://localhost:7880", "devkey", "devsecret_must_be_at_least_32_characters_long_12345");
        meetingService = new MeetingService(
                meetingRepository,
                userService,
                presenceService,
                ice,
                lk,
                calendarInviteService,
                auditLogService,
                new InputSanitizer(),
                redisMessageRelay
        );
    }

    @Test
    void createJoinWaitingRoomAdmitMuteAllLockAndEnd_enforceServerControls() {
        User host = user("u1", "Alice", "alice@example.com");
        User guest = user("u2", "Bob", "bob@example.com");

        when(userService.getUserEntityById("u1")).thenReturn(host);
        when(userService.getUserEntityById("u2")).thenReturn(guest);
        when(meetingRepository.findByCode(anyString())).thenReturn(Optional.empty());
        when(meetingRepository.save(any(Meeting.class))).thenAnswer(inv -> {
            Meeting m = inv.getArgument(0);
            if (m.getId() == null) m.setId("meet-1");
            return m;
        });

        MeetingDto created = meetingService.createMeeting("u1", new CreateMeetingRequest(
                "Architecture Review",
                Instant.now().plus(1, ChronoUnit.HOURS),
                true,
                false,
                List.of("bob@example.com")
        ));

        assertThat(created.status()).isEqualTo(MeetingStatus.SCHEDULED);
        assertThat(created.waitingRoom()).isTrue();
        verify(calendarInviteService).sendMeetingInvite(any(), eq(host), eq(List.of("bob@example.com")), eq(false));

        // Re-wire findByCode to return the created meeting
        Meeting stored = new Meeting();
        stored.setId("meet-1");
        stored.setCode(created.code());
        stored.setTitle("Architecture Review");
        stored.setHostId("u1");
        stored.setWaitingRoom(true);
        stored.setStatus(MeetingStatus.ACTIVE);
        when(meetingRepository.findByCode(created.code())).thenReturn(Optional.of(stored));

        // Guest joining with waitingRoom=true is placed in WAITING without LiveKit token
        MeetingJoinResponse guestJoin = meetingService.joinMeeting(created.code(), "u2");
        assertThat(guestJoin.participantState()).isEqualTo(ParticipantState.WAITING);
        assertThat(guestJoin.livekitToken()).isNull();

        // Non-host cannot invoke host controls
        assertThatThrownBy(() -> meetingService.muteAll(created.code(), "u2"))
                .isInstanceOf(ForbiddenException.class);

        // Host admits guest, then guest joins with LiveKit token
        MeetingDto admitted = meetingService.admitParticipant(created.code(), "u1", "u2");
        assertThat(admitted.participants().get(0).state()).isEqualTo(ParticipantState.ADMITTED);

        MeetingJoinResponse guestAdmittedJoin = meetingService.joinMeeting(created.code(), "u2");
        assertThat(guestAdmittedJoin.participantState()).isEqualTo(ParticipantState.ADMITTED);
        assertThat(guestAdmittedJoin.sfuMode()).isEqualTo("livekit");
        assertThat(guestAdmittedJoin.livekitToken()).isNotBlank();

        // Host mutes all, locks, attaches recording, and ends meeting
        meetingService.muteAll(created.code(), "u1");
        assertThat(stored.getParticipants().get(0).isMuted()).isTrue();

        meetingService.setLocked(created.code(), "u1", true);
        assertThat(stored.isLocked()).isTrue();

        meetingService.attachRecording(created.code(), "u1", "/api/media/files/rec-12345");
        assertThat(stored.getRecordingUrl()).isEqualTo("/api/media/files/rec-12345");

        MeetingDto ended = meetingService.endMeeting(created.code(), "u1");
        assertThat(ended.status()).isEqualTo(MeetingStatus.ENDED);
        verify(auditLogService, atLeast(4)).record(eq("u1"), anyString(), eq("MEETING"), eq("meet-1"), any());
    }

    private User user(String id, String name, String email) {
        User u = new User();
        u.setId(id);
        u.setName(name);
        u.setEmail(email);
        return u;
    }
}
