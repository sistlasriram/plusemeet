package com.pulsemeet.model;

import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.CompoundIndexes;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Document(collection = "chats")
@CompoundIndexes({
    @CompoundIndex(name = "chat_member_updated_idx", def = "{'members.userId': 1, 'updatedAt': -1}")
})
public class Chat {

    @Id
    private String id;

    private ChatType type;

    /**
     * Canonical sorted pair "userIdA:userIdB" for DIRECT chats to guarantee uniqueness.
     */
    @Indexed(unique = true, sparse = true)
    private String directKey;

    private List<ChatMember> members = new ArrayList<>();

    private String name;

    private String avatar;

    private List<String> pinnedMessageIds = new ArrayList<>();

    private String createdBy;

    private LastMessageSnapshot lastMessageSnapshot;

    private Instant updatedAt;

    @CreatedDate
    private Instant createdAt;

    public Chat() {}

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public ChatType getType() { return type; }
    public void setType(ChatType type) { this.type = type; }

    public String getDirectKey() { return directKey; }
    public void setDirectKey(String directKey) { this.directKey = directKey; }

    public List<ChatMember> getMembers() { return members; }
    public void setMembers(List<ChatMember> members) { this.members = members; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getAvatar() { return avatar; }
    public void setAvatar(String avatar) { this.avatar = avatar; }

    public List<String> getPinnedMessageIds() { return pinnedMessageIds; }
    public void setPinnedMessageIds(List<String> pinnedMessageIds) { this.pinnedMessageIds = pinnedMessageIds; }

    public String getCreatedBy() { return createdBy; }
    public void setCreatedBy(String createdBy) { this.createdBy = createdBy; }

    public LastMessageSnapshot getLastMessageSnapshot() { return lastMessageSnapshot; }
    public void setLastMessageSnapshot(LastMessageSnapshot lastMessageSnapshot) { this.lastMessageSnapshot = lastMessageSnapshot; }

    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }

    public static class ChatMember {
        private String userId;
        private ChatRole role = ChatRole.MEMBER;
        private Instant joinedAt;
        private String lastReadMessageId;
        private boolean muted;

        public ChatMember() {}

        public ChatMember(String userId, ChatRole role, Instant joinedAt) {
            this.userId = userId;
            this.role = role;
            this.joinedAt = joinedAt;
        }

        public String getUserId() { return userId; }
        public void setUserId(String userId) { this.userId = userId; }

        public ChatRole getRole() { return role; }
        public void setRole(ChatRole role) { this.role = role; }

        public Instant getJoinedAt() { return joinedAt; }
        public void setJoinedAt(Instant joinedAt) { this.joinedAt = joinedAt; }

        public String getLastReadMessageId() { return lastReadMessageId; }
        public void setLastReadMessageId(String lastReadMessageId) { this.lastReadMessageId = lastReadMessageId; }

        public boolean isMuted() { return muted; }
        public void setMuted(boolean muted) { this.muted = muted; }
    }

    public static class LastMessageSnapshot {
        private String messageId;
        private String senderId;
        private String senderName;
        private MessageType type;
        private String contentPreview;
        private Instant createdAt;

        public LastMessageSnapshot() {}

        public LastMessageSnapshot(String messageId, String senderId, String senderName,
                                   MessageType type, String contentPreview, Instant createdAt) {
            this.messageId = messageId;
            this.senderId = senderId;
            this.senderName = senderName;
            this.type = type;
            this.contentPreview = contentPreview;
            this.createdAt = createdAt;
        }

        public String getMessageId() { return messageId; }
        public void setMessageId(String messageId) { this.messageId = messageId; }

        public String getSenderId() { return senderId; }
        public void setSenderId(String senderId) { this.senderId = senderId; }

        public String getSenderName() { return senderName; }
        public void setSenderName(String senderName) { this.senderName = senderName; }

        public MessageType getType() { return type; }
        public void setType(MessageType type) { this.type = type; }

        public String getContentPreview() { return contentPreview; }
        public void setContentPreview(String contentPreview) { this.contentPreview = contentPreview; }

        public Instant getCreatedAt() { return createdAt; }
        public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    }
}
