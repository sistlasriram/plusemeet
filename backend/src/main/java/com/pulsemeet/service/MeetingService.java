package com.pulsemeet.service;

import com.pulsemeet.dto.rtc.*;
import com.pulsemeet.exception.BadRequestException;
import com.pulsemeet.exception.ForbiddenException;
import com.pulsemeet.exception.ResourceNotFoundException;
import com.pulsemeet.model.*;
import com.pulsemeet.repository.MeetingRepository;
import com.pulsemeet.security.InputSanitizer;
import com.pulsemeet.websocket.RedisChatEvent;
import com.pulsemeet.websocket.RedisMessageRelay;
import com.pulsemeet.websocket.WsEvent;
import com.pulsemeet.websocket.WsEventType;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.*;

@Service
public class MeetingService {

    private static final String CODE_CHARS = "abcdefghjkmnpqrstuvwxyz23456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final MeetingRepository meetingRepository;
    private final UserService userService;
    private final PresenceService presenceService;
    private final IceServerService iceServerService;
    private final LiveKitTokenService liveKitTokenService;
    private final CalendarInviteService calendarInviteService;
    private final AuditLogService auditLogService;
    private final InputSanitizer inputSanitizer;
    private final RedisMessageRelay redisMessageRelay;

    public MeetingService(
            MeetingRepository meetingRepository,
            UserService userService,
            PresenceService presenceService,
            IceServerService iceServerService,
            LiveKitTokenService liveKitTokenService,
            CalendarInviteService calendarInviteService,
            AuditLogService auditLogService,
            InputSanitizer inputSanitizer,
            RedisMessageRelay redisMessageRelay
    ) {
        this.meetingRepository = meetingRepository;
        this.userService = userService;
        this.presenceService = presenceService;
        this.iceServerService = iceServerService;
        this.liveKitTokenService = liveKitTokenService;
        this.calendarInviteService = calendarInviteService;
        this.auditLogService = auditLogService;
        this.inputSanitizer = inputSanitizer;
        this.redisMessageRelay = redisMessageRelay;
    }

    public MeetingDto createMeeting(String hostId, CreateMeetingRequest request) {
        User host = userService.getUserEntityById(hostId);
        String cleanTitle = inputSanitizer.sanitizePlainText(request.title());
        if (cleanTitle == null || cleanTitle.length() < 2) {
            throw new BadRequestException("INVALID_TITLE", "Meeting title must be at least 2 characters");
        }

        Meeting meeting = new Meeting();
        meeting.setCode(generateUniqueCode());
        meeting.setTitle(cleanTitle);
        meeting.setHostId(hostId);
        meeting.setScheduledAt(request.scheduledAt());
        boolean isFuture = request.scheduledAt() != null && request.scheduledAt().isAfter(Instant.now());
        meeting.setStatus(isFuture ? MeetingStatus.SCHEDULED : MeetingStatus.ACTIVE);
        meeting.setWaitingRoom(request.waitingRoom());
        meeting.setLocked(false);
        Meeting.MeetingSettings settings = new Meeting.MeetingSettings();
        settings.setMuteOnJoin(request.muteOnJoin());
        meeting.setSettings(settings);

        if (request.invitedEmails() != null) {
            List<String> cleanEmails = request.invitedEmails().stream()
                    .map(e -> e.trim().toLowerCase(Locale.ROOT))
                    .filter(e -> e.contains("@"))
                    .distinct()
                    .toList();
            meeting.setInvitedEmails(new ArrayList<>(cleanEmails));
        }

        meeting = meetingRepository.save(meeting);

        if (!meeting.getInvitedEmails().isEmpty()) {
            calendarInviteService.sendMeetingInvite(meeting, host, meeting.getInvitedEmails(), false);
        }

        return toDto(meeting);
    }

    public List<MeetingDto> listUserMeetings(String userId) {
        User user = userService.getUserEntityById(userId);
        return meetingRepository.findRelevantMeetings(userId, user.getEmail())
                .stream()
                .map(this::toDto)
                .toList();
    }

    public MeetingDto getMeetingByCode(String code) {
        return toDto(findByCodeOrThrow(code));
    }

    public MeetingJoinResponse joinMeeting(String code, String userId) {
        Meeting meeting = findByCodeOrThrow(code);
        if (meeting.getStatus() == MeetingStatus.ENDED) {
            throw new BadRequestException("MEETING_ENDED", "This meeting has already ended");
        }

        User user = userService.getUserEntityById(userId);
        boolean isHost = meeting.getHostId().equals(userId);

        if (meeting.getStatus() == MeetingStatus.SCHEDULED && isHost) {
            meeting.setStatus(MeetingStatus.ACTIVE);
        }

        Optional<Meeting.MeetingParticipant> existingOpt = meeting.getParticipants().stream()
                .filter(p -> p.getUserId().equals(userId))
                .findFirst();

        if (existingOpt.isPresent() && existingOpt.get().getState() == ParticipantState.REMOVED) {
            throw new ForbiddenException("MEETING_REMOVED", "You were removed from this meeting");
        }

        if (meeting.isLocked() && !isHost
                && (existingOpt.isEmpty() || existingOpt.get().getState() != ParticipantState.ADMITTED)) {
            throw new ForbiddenException("MEETING_LOCKED", "This meeting is locked by the host");
        }

        ParticipantState targetState = ParticipantState.ADMITTED;
        if (meeting.isWaitingRoom() && !isHost
                && (existingOpt.isEmpty() || existingOpt.get().getState() != ParticipantState.ADMITTED)) {
            targetState = ParticipantState.WAITING;
        }

        Meeting.MeetingParticipant participant;
        if (existingOpt.isPresent()) {
            participant = existingOpt.get();
            participant.setState(targetState);
            participant.setName(user.getName());
            participant.setAvatarUrl(user.getAvatarUrl());
        } else {
            participant = new Meeting.MeetingParticipant(
                    userId, user.getName(), user.getAvatarUrl(), targetState, Instant.now());
            participant.setMuted(!isHost && meeting.getSettings().isMuteOnJoin());
            meeting.getParticipants().add(participant);
        }

        meeting = meetingRepository.save(meeting);
        MeetingDto dto = toDto(meeting);

        if (targetState == ParticipantState.WAITING) {
            redisMessageRelay.publishEvent(new RedisChatEvent(
                    WsEvent.of(WsEventType.MEETING_WAITING_ROOM, meeting.getCode(), dto),
                    List.of(meeting.getHostId())
            ));
            return new MeetingJoinResponse(dto, ParticipantState.WAITING, "waiting", null, null, List.of());
        }

        presenceService.updatePresence(userId, PresenceStatus.IN_CALL);
        broadcastMeetingUpdate(meeting, WsEventType.MEETING_UPDATED);

        boolean useLiveKit = liveKitTokenService.isConfigured();
        String sfuMode = useLiveKit ? "livekit" : "mesh";
        String livekitToken = useLiveKit
                ? liveKitTokenService.generateJoinToken(meeting.getCode(), userId, user.getName(), isHost)
                : null;

        return new MeetingJoinResponse(
                dto,
                ParticipantState.ADMITTED,
                sfuMode,
                useLiveKit ? liveKitTokenService.getLivekitUrl() : null,
                livekitToken,
                iceServerService.getIceServersForUser(userId)
        );
    }

    public MeetingDto leaveMeeting(String code, String userId) {
        Meeting meeting = findByCodeOrThrow(code);
        meeting.getParticipants().removeIf(p -> p.getUserId().equals(userId));
        meeting = meetingRepository.save(meeting);
        presenceService.updatePresence(userId, PresenceStatus.ONLINE);
        broadcastMeetingUpdate(meeting, WsEventType.MEETING_UPDATED);
        return toDto(meeting);
    }

    public MeetingDto admitParticipant(String code, String hostId, String targetUserId) {
        Meeting meeting = requireHost(code, hostId);
        Meeting.MeetingParticipant participant = findParticipantOrThrow(meeting, targetUserId);
        participant.setState(ParticipantState.ADMITTED);
        meeting = meetingRepository.save(meeting);
        auditLogService.record(hostId, "ADMIT_PARTICIPANT", "MEETING", meeting.getId(),
                Map.of("targetUserId", targetUserId));
        broadcastMeetingUpdate(meeting, WsEventType.MEETING_UPDATED);
        return toDto(meeting);
    }

    public MeetingDto rejectParticipant(String code, String hostId, String targetUserId) {
        Meeting meeting = requireHost(code, hostId);
        Meeting.MeetingParticipant participant = findParticipantOrThrow(meeting, targetUserId);
        participant.setState(ParticipantState.REMOVED);
        meeting = meetingRepository.save(meeting);
        auditLogService.record(hostId, "REJECT_PARTICIPANT", "MEETING", meeting.getId(),
                Map.of("targetUserId", targetUserId));
        redisMessageRelay.publishEvent(new RedisChatEvent(
                WsEvent.of(WsEventType.MEETING_REMOVED, meeting.getCode(), Map.of("code", meeting.getCode())),
                List.of(targetUserId)
        ));
        broadcastMeetingUpdate(meeting, WsEventType.MEETING_UPDATED);
        return toDto(meeting);
    }

    public MeetingDto removeParticipant(String code, String hostId, String targetUserId) {
        Meeting meeting = requireHost(code, hostId);
        if (hostId.equals(targetUserId)) {
            throw new BadRequestException("CANNOT_REMOVE_HOST", "Host cannot remove themselves");
        }
        Meeting.MeetingParticipant participant = findParticipantOrThrow(meeting, targetUserId);
        participant.setState(ParticipantState.REMOVED);
        meeting = meetingRepository.save(meeting);
        presenceService.updatePresence(targetUserId, PresenceStatus.ONLINE);
        auditLogService.record(hostId, "REMOVE_PARTICIPANT", "MEETING", meeting.getId(),
                Map.of("targetUserId", targetUserId));
        redisMessageRelay.publishEvent(new RedisChatEvent(
                WsEvent.of(WsEventType.MEETING_REMOVED, meeting.getCode(), Map.of("code", meeting.getCode())),
                List.of(targetUserId)
        ));
        broadcastMeetingUpdate(meeting, WsEventType.MEETING_UPDATED);
        return toDto(meeting);
    }

    public MeetingDto muteAll(String code, String hostId) {
        Meeting meeting = requireHost(code, hostId);
        List<String> targets = new ArrayList<>();
        for (Meeting.MeetingParticipant p : meeting.getParticipants()) {
            if (!p.getUserId().equals(hostId) && p.getState() == ParticipantState.ADMITTED) {
                p.setMuted(true);
                targets.add(p.getUserId());
            }
        }
        meeting = meetingRepository.save(meeting);
        auditLogService.record(hostId, "MUTE_ALL", "MEETING", meeting.getId(), Map.of());
        if (!targets.isEmpty()) {
            redisMessageRelay.publishEvent(new RedisChatEvent(
                    WsEvent.of(WsEventType.MEETING_MUTE_ALL, meeting.getCode(), Map.of("code", meeting.getCode())),
                    targets
            ));
        }
        broadcastMeetingUpdate(meeting, WsEventType.MEETING_UPDATED);
        return toDto(meeting);
    }

    public MeetingDto setLocked(String code, String hostId, boolean locked) {
        Meeting meeting = requireHost(code, hostId);
        meeting.setLocked(locked);
        meeting = meetingRepository.save(meeting);
        auditLogService.record(hostId, locked ? "LOCK_MEETING" : "UNLOCK_MEETING",
                "MEETING", meeting.getId(), Map.of("locked", locked));
        broadcastMeetingUpdate(meeting, WsEventType.MEETING_UPDATED);
        return toDto(meeting);
    }

    public MeetingDto setWaitingRoom(String code, String hostId, boolean enabled) {
        Meeting meeting = requireHost(code, hostId);
        meeting.setWaitingRoom(enabled);
        meeting = meetingRepository.save(meeting);
        auditLogService.record(hostId, "TOGGLE_WAITING_ROOM", "MEETING", meeting.getId(),
                Map.of("waitingRoom", enabled));
        broadcastMeetingUpdate(meeting, WsEventType.MEETING_UPDATED);
        return toDto(meeting);
    }

    public MeetingDto transferHost(String code, String hostId, String newHostId) {
        Meeting meeting = requireHost(code, hostId);
        Meeting.MeetingParticipant target = findParticipantOrThrow(meeting, newHostId);
        if (target.getState() != ParticipantState.ADMITTED) {
            throw new BadRequestException("TARGET_NOT_ADMITTED", "New host must be an admitted participant");
        }
        meeting.setHostId(newHostId);
        meeting = meetingRepository.save(meeting);
        auditLogService.record(hostId, "TRANSFER_HOST", "MEETING", meeting.getId(),
                Map.of("newHostId", newHostId));
        broadcastMeetingUpdate(meeting, WsEventType.MEETING_UPDATED);
        return toDto(meeting);
    }

    public MeetingDto endMeeting(String code, String hostId) {
        Meeting meeting = requireHost(code, hostId);
        List<String> recipientIds = extractActiveParticipantIds(meeting);
        meeting.setStatus(MeetingStatus.ENDED);
        meeting = meetingRepository.save(meeting);
        for (String uid : recipientIds) {
            presenceService.updatePresence(uid, PresenceStatus.ONLINE);
        }
        auditLogService.record(hostId, "END_MEETING", "MEETING", meeting.getId(), Map.of());
        if (!recipientIds.isEmpty()) {
            redisMessageRelay.publishEvent(new RedisChatEvent(
                    WsEvent.of(WsEventType.MEETING_ENDED, meeting.getCode(), toDto(meeting)),
                    recipientIds
            ));
        }
        return toDto(meeting);
    }

    public MeetingDto attachRecording(String code, String userId, String recordingUrl) {
        Meeting meeting = requireHost(code, userId);
        String safeUrl = recordingUrl.startsWith("/api/media/files/")
                ? recordingUrl
                : inputSanitizer.sanitizeUrl(recordingUrl);
        if (safeUrl == null) {
            throw new BadRequestException("INVALID_RECORDING_URL", "Invalid recording URL");
        }
        meeting.setRecordingUrl(safeUrl);
        meeting = meetingRepository.save(meeting);
        auditLogService.record(userId, "ATTACH_RECORDING", "MEETING", meeting.getId(),
                Map.of("recordingUrl", safeUrl));
        broadcastMeetingUpdate(meeting, WsEventType.MEETING_UPDATED);
        return toDto(meeting);
    }

    public String buildIcsForMeeting(String code) {
        Meeting meeting = findByCodeOrThrow(code);
        User host = userService.getUserEntityById(meeting.getHostId());
        return calendarInviteService.buildIcsContent(meeting, host);
    }

    public void relaySignal(String senderId, MeetingSignalPayload payload) {
        Meeting meeting = requireAdmittedParticipant(payload.meetingCode(), senderId);
        boolean targetAdmitted = meeting.getParticipants().stream()
                .anyMatch(p -> p.getUserId().equals(payload.targetUserId()) && p.getState() == ParticipantState.ADMITTED);
        if (!targetAdmitted) {
            throw new ForbiddenException("TARGET_NOT_IN_MEETING", "Target user is not admitted in this meeting");
        }

        redisMessageRelay.publishEvent(new RedisChatEvent(
                WsEvent.of(WsEventType.MEETING_SIGNAL, meeting.getCode(), Map.of(
                        "meetingCode", meeting.getCode(),
                        "fromUserId", senderId,
                        "signalType", payload.signalType(),
                        "data", payload.data() != null ? payload.data() : Map.of()
                )),
                List.of(payload.targetUserId())
        ));
    }

    public void toggleHandRaise(String code, String userId, boolean raised) {
        Meeting meeting = requireAdmittedParticipant(code, userId);
        meeting.getParticipants().stream()
                .filter(p -> p.getUserId().equals(userId))
                .findFirst()
                .ifPresent(p -> p.setHandRaised(raised));
        meeting = meetingRepository.save(meeting);
        broadcastMeetingUpdate(meeting, WsEventType.MEETING_HAND_RAISE);
    }

    public void sendReaction(String code, String userId, String emoji) {
        Meeting meeting = requireAdmittedParticipant(code, userId);
        User user = userService.getUserEntityById(userId);
        String cleanEmoji = inputSanitizer.sanitizePlainText(emoji);
        if (cleanEmoji == null || cleanEmoji.isBlank()) {
            return;
        }
        redisMessageRelay.publishEvent(new RedisChatEvent(
                WsEvent.of(WsEventType.MEETING_REACTION, meeting.getCode(), Map.of(
                        "meetingCode", meeting.getCode(),
                        "userId", userId,
                        "userName", user.getName(),
                        "emoji", cleanEmoji
                )),
                extractActiveParticipantIds(meeting)
        ));
    }

    public void sendMeetingChat(String code, String userId, String rawContent) {
        Meeting meeting = requireAdmittedParticipant(code, userId);
        if (!meeting.getSettings().isAllowChat()) {
            throw new ForbiddenException("MEETING_CHAT_DISABLED", "Chat is disabled in this meeting");
        }
        User user = userService.getUserEntityById(userId);
        String cleanContent = inputSanitizer.sanitizePlainText(rawContent);
        if (cleanContent == null || cleanContent.isBlank()) {
            return;
        }
        redisMessageRelay.publishEvent(new RedisChatEvent(
                WsEvent.of(WsEventType.MEETING_CHAT, meeting.getCode(), Map.of(
                        "id", UUID.randomUUID().toString(),
                        "meetingCode", meeting.getCode(),
                        "senderId", userId,
                        "senderName", user.getName(),
                        "content", cleanContent,
                        "createdAt", Instant.now().toString()
                )),
                extractActiveParticipantIds(meeting)
        ));
    }

    public void relayWhiteboardEvent(String code, String userId, Map<String, Object> drawData) {
        Meeting meeting = requireAdmittedParticipant(code, userId);
        List<String> targets = extractActiveParticipantIds(meeting).stream()
                .filter(id -> !id.equals(userId))
                .toList();
        if (!targets.isEmpty()) {
            redisMessageRelay.publishEvent(new RedisChatEvent(
                    WsEvent.of(WsEventType.WHITEBOARD_EVENT, meeting.getCode(), drawData),
                    targets
            ));
        }
    }

    private Meeting requireHost(String code, String actorId) {
        Meeting meeting = findByCodeOrThrow(code);
        if (!meeting.getHostId().equals(actorId)) {
            throw new ForbiddenException("HOST_REQUIRED", "Only the meeting host can perform this action");
        }
        return meeting;
    }

    private Meeting requireAdmittedParticipant(String code, String userId) {
        Meeting meeting = findByCodeOrThrow(code);
        boolean admitted = meeting.getParticipants().stream()
                .anyMatch(p -> p.getUserId().equals(userId) && p.getState() == ParticipantState.ADMITTED);
        if (!admitted) {
            throw new ForbiddenException("NOT_ADMITTED", "You are not an admitted participant in this meeting");
        }
        return meeting;
    }

    private Meeting findByCodeOrThrow(String code) {
        return meetingRepository.findByCode(code.trim().toLowerCase(Locale.ROOT))
                .orElseThrow(() -> new ResourceNotFoundException("MEETING_NOT_FOUND", "Meeting not found"));
    }

    private Meeting.MeetingParticipant findParticipantOrThrow(Meeting meeting, String userId) {
        return meeting.getParticipants().stream()
                .filter(p -> p.getUserId().equals(userId))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("PARTICIPANT_NOT_FOUND", "Participant not found"));
    }

    private void broadcastMeetingUpdate(Meeting meeting, WsEventType eventType) {
        List<String> recipientIds = extractAllParticipantAndHostIds(meeting);
        if (!recipientIds.isEmpty()) {
            redisMessageRelay.publishEvent(new RedisChatEvent(
                    WsEvent.of(eventType, meeting.getCode(), toDto(meeting)),
                    recipientIds
            ));
        }
    }

    private List<String> extractActiveParticipantIds(Meeting meeting) {
        return meeting.getParticipants().stream()
                .filter(p -> p.getState() == ParticipantState.ADMITTED)
                .map(Meeting.MeetingParticipant::getUserId)
                .distinct()
                .toList();
    }

    private List<String> extractAllParticipantAndHostIds(Meeting meeting) {
        Set<String> ids = new LinkedHashSet<>();
        ids.add(meeting.getHostId());
        meeting.getParticipants().stream()
                .filter(p -> p.getState() != ParticipantState.REMOVED)
                .forEach(p -> ids.add(p.getUserId()));
        return new ArrayList<>(ids);
    }

    private MeetingDto toDto(Meeting m) {
        List<MeetingParticipantDto> pDtos = m.getParticipants().stream()
                .map(p -> new MeetingParticipantDto(
                        p.getUserId(), p.getName(), p.getAvatarUrl(),
                        p.getState(), p.isMuted(), p.isVideoOff(), p.isHandRaised(), p.getJoinedAt()))
                .toList();
        return new MeetingDto(
                m.getId(),
                m.getCode(),
                m.getTitle(),
                m.getHostId(),
                m.getScheduledAt(),
                m.getStatus(),
                m.isWaitingRoom(),
                m.isLocked(),
                m.getRecordingUrl(),
                m.getSettings().isAllowChat(),
                m.getSettings().isAllowScreenShare(),
                m.getSettings().isMuteOnJoin(),
                pDtos,
                m.getInvitedEmails(),
                m.getCreatedAt()
        );
    }

    private String generateUniqueCode() {
        for (int attempt = 0; attempt < 5; attempt++) {
            String candidate = randomSegment(3) + "-" + randomSegment(4) + "-" + randomSegment(3);
            if (meetingRepository.findByCode(candidate).isEmpty()) {
                return candidate;
            }
        }
        return UUID.randomUUID().toString().substring(0, 12);
    }

    private String randomSegment(int length) {
        StringBuilder sb = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            sb.append(CODE_CHARS.charAt(RANDOM.nextInt(CODE_CHARS.length())));
        }
        return sb.toString();
    }
}
