package com.pulsemeet.model;

import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Document(collection = "meetings")
public class Meeting {

    @Id
    private String id;

    @Indexed(unique = true)
    private String code;

    private String title;

    @Indexed
    private String hostId;

    private Instant scheduledAt;

    private MeetingStatus status = MeetingStatus.ACTIVE;

    private List<MeetingParticipant> participants = new ArrayList<>();

    private boolean waitingRoom;

    private boolean locked;

    private String recordingUrl;

    private MeetingSettings settings = new MeetingSettings();

    private List<String> invitedEmails = new ArrayList<>();

    private boolean reminderSent;

    @CreatedDate
    private Instant createdAt;

    @LastModifiedDate
    private Instant updatedAt;

    public Meeting() {}

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getHostId() { return hostId; }
    public void setHostId(String hostId) { this.hostId = hostId; }

    public Instant getScheduledAt() { return scheduledAt; }
    public void setScheduledAt(Instant scheduledAt) { this.scheduledAt = scheduledAt; }

    public MeetingStatus getStatus() { return status; }
    public void setStatus(MeetingStatus status) { this.status = status; }

    public List<MeetingParticipant> getParticipants() { return participants; }
    public void setParticipants(List<MeetingParticipant> participants) { this.participants = participants; }

    public boolean isWaitingRoom() { return waitingRoom; }
    public void setWaitingRoom(boolean waitingRoom) { this.waitingRoom = waitingRoom; }

    public boolean isLocked() { return locked; }
    public void setLocked(boolean locked) { this.locked = locked; }

    public String getRecordingUrl() { return recordingUrl; }
    public void setRecordingUrl(String recordingUrl) { this.recordingUrl = recordingUrl; }

    public MeetingSettings getSettings() { return settings; }
    public void setSettings(MeetingSettings settings) { this.settings = settings; }

    public List<String> getInvitedEmails() { return invitedEmails; }
    public void setInvitedEmails(List<String> invitedEmails) { this.invitedEmails = invitedEmails; }

    public boolean isReminderSent() { return reminderSent; }
    public void setReminderSent(boolean reminderSent) { this.reminderSent = reminderSent; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }

    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }

    public static class MeetingParticipant {
        private String userId;
        private String name;
        private String avatarUrl;
        private ParticipantState state = ParticipantState.ADMITTED;
        private boolean muted;
        private boolean videoOff;
        private boolean handRaised;
        private Instant joinedAt;

        public MeetingParticipant() {}

        public MeetingParticipant(String userId, String name, String avatarUrl, ParticipantState state, Instant joinedAt) {
            this.userId = userId;
            this.name = name;
            this.avatarUrl = avatarUrl;
            this.state = state;
            this.joinedAt = joinedAt;
        }

        public String getUserId() { return userId; }
        public void setUserId(String userId) { this.userId = userId; }

        public String getName() { return name; }
        public void setName(String name) { this.name = name; }

        public String getAvatarUrl() { return avatarUrl; }
        public void setAvatarUrl(String avatarUrl) { this.avatarUrl = avatarUrl; }

        public ParticipantState getState() { return state; }
        public void setState(ParticipantState state) { this.state = state; }

        public boolean isMuted() { return muted; }
        public void setMuted(boolean muted) { this.muted = muted; }

        public boolean isVideoOff() { return videoOff; }
        public void setVideoOff(boolean videoOff) { this.videoOff = videoOff; }

        public boolean isHandRaised() { return handRaised; }
        public void setHandRaised(boolean handRaised) { this.handRaised = handRaised; }

        public Instant getJoinedAt() { return joinedAt; }
        public void setJoinedAt(Instant joinedAt) { this.joinedAt = joinedAt; }
    }

    public static class MeetingSettings {
        private boolean allowChat = true;
        private boolean allowScreenShare = true;
        private boolean muteOnJoin = false;

        public MeetingSettings() {}

        public boolean isAllowChat() { return allowChat; }
        public void setAllowChat(boolean allowChat) { this.allowChat = allowChat; }

        public boolean isAllowScreenShare() { return allowScreenShare; }
        public void setAllowScreenShare(boolean allowScreenShare) { this.allowScreenShare = allowScreenShare; }

        public boolean isMuteOnJoin() { return muteOnJoin; }
        public void setMuteOnJoin(boolean muteOnJoin) { this.muteOnJoin = muteOnJoin; }
    }
}
