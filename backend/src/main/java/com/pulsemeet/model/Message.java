package com.pulsemeet.model;

import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.CompoundIndexes;
import org.springframework.data.mongodb.core.index.TextIndexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Document(collection = "messages")
@CompoundIndexes({
    @CompoundIndex(name = "chat_created_id_idx", def = "{'chatId': 1, 'createdAt': -1, '_id': -1}"),
    @CompoundIndex(name = "chat_client_msg_id_idx", def = "{'chatId': 1, 'senderId': 1, 'clientMessageId': 1}", unique = true, sparse = true)
})
public class Message {

    @Id
    private String id;

    private String chatId;

    private String senderId;

    private String clientMessageId;

    private MessageType type = MessageType.TEXT;

    @TextIndexed
    private String content;

    private List<Attachment> attachments = new ArrayList<>();

    private String replyToId;

    private String forwardedFrom;

    private List<String> mentions = new ArrayList<>();

    private List<Reaction> reactions = new ArrayList<>();

    private Set<String> deliveredTo = new HashSet<>();

    private Set<String> seenBy = new HashSet<>();

    private Instant editedAt;

    private boolean deletedForEveryone;

    private Set<String> deletedFor = new HashSet<>();

    private LinkPreview linkPreview;

    private boolean encrypted;

    private String encryptionIv;

    private String pollId;

    @CreatedDate
    private Instant createdAt;

    public Message() {}

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getChatId() { return chatId; }
    public void setChatId(String chatId) { this.chatId = chatId; }

    public String getSenderId() { return senderId; }
    public void setSenderId(String senderId) { this.senderId = senderId; }

    public String getClientMessageId() { return clientMessageId; }
    public void setClientMessageId(String clientMessageId) { this.clientMessageId = clientMessageId; }

    public MessageType getType() { return type; }
    public void setType(MessageType type) { this.type = type; }

    public String getContent() { return content; }
    public void setContent(String content) { this.content = content; }

    public List<Attachment> getAttachments() { return attachments; }
    public void setAttachments(List<Attachment> attachments) { this.attachments = attachments; }

    public String getReplyToId() { return replyToId; }
    public void setReplyToId(String replyToId) { this.replyToId = replyToId; }

    public String getForwardedFrom() { return forwardedFrom; }
    public void setForwardedFrom(String forwardedFrom) { this.forwardedFrom = forwardedFrom; }

    public List<String> getMentions() { return mentions; }
    public void setMentions(List<String> mentions) { this.mentions = mentions; }

    public List<Reaction> getReactions() { return reactions; }
    public void setReactions(List<Reaction> reactions) { this.reactions = reactions; }

    public Set<String> getDeliveredTo() { return deliveredTo; }
    public void setDeliveredTo(Set<String> deliveredTo) { this.deliveredTo = deliveredTo; }

    public Set<String> getSeenBy() { return seenBy; }
    public void setSeenBy(Set<String> seenBy) { this.seenBy = seenBy; }

    public Instant getEditedAt() { return editedAt; }
    public void setEditedAt(Instant editedAt) { this.editedAt = editedAt; }

    public boolean isDeletedForEveryone() { return deletedForEveryone; }
    public void setDeletedForEveryone(boolean deletedForEveryone) { this.deletedForEveryone = deletedForEveryone; }

    public Set<String> getDeletedFor() { return deletedFor; }
    public void setDeletedFor(Set<String> deletedFor) { this.deletedFor = deletedFor; }

    public LinkPreview getLinkPreview() { return linkPreview; }
    public void setLinkPreview(LinkPreview linkPreview) { this.linkPreview = linkPreview; }

    public boolean isEncrypted() { return encrypted; }
    public void setEncrypted(boolean encrypted) { this.encrypted = encrypted; }

    public String getEncryptionIv() { return encryptionIv; }
    public void setEncryptionIv(String encryptionIv) { this.encryptionIv = encryptionIv; }

    public String getPollId() { return pollId; }
    public void setPollId(String pollId) { this.pollId = pollId; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }

    public static class Attachment {
        private String url;
        private String fileName;
        private String mimeType;
        private long sizeBytes;
        private Integer durationSeconds;

        public Attachment() {}

        public String getUrl() { return url; }
        public void setUrl(String url) { this.url = url; }

        public String getFileName() { return fileName; }
        public void setFileName(String fileName) { this.fileName = fileName; }

        public String getMimeType() { return mimeType; }
        public void setMimeType(String mimeType) { this.mimeType = mimeType; }

        public long getSizeBytes() { return sizeBytes; }
        public void setSizeBytes(long sizeBytes) { this.sizeBytes = sizeBytes; }

        public Integer getDurationSeconds() { return durationSeconds; }
        public void setDurationSeconds(Integer durationSeconds) { this.durationSeconds = durationSeconds; }
    }

    public static class Reaction {
        private String emoji;
        private Set<String> userIds = new HashSet<>();

        public Reaction() {}

        public String getEmoji() { return emoji; }
        public void setEmoji(String emoji) { this.emoji = emoji; }

        public Set<String> getUserIds() { return userIds; }
        public void setUserIds(Set<String> userIds) { this.userIds = userIds; }
    }

    public static class LinkPreview {
        private String url;
        private String title;
        private String description;
        private String imageUrl;

        public LinkPreview() {}

        public String getUrl() { return url; }
        public void setUrl(String url) { this.url = url; }

        public String getTitle() { return title; }
        public void setTitle(String title) { this.title = title; }

        public String getDescription() { return description; }
        public void setDescription(String description) { this.description = description; }

        public String getImageUrl() { return imageUrl; }
        public void setImageUrl(String imageUrl) { this.imageUrl = imageUrl; }
    }
}
