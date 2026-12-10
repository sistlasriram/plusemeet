package com.pulsemeet.model;

import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Document(collection = "polls")
public class Poll {

    @Id
    private String id;

    @Indexed
    private String chatId;

    private String createdBy;

    private String question;

    private boolean allowMultiple;

    private List<PollOption> options = new ArrayList<>();

    private boolean closed;

    @CreatedDate
    private Instant createdAt;

    public Poll() {}

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getChatId() { return chatId; }
    public void setChatId(String chatId) { this.chatId = chatId; }

    public String getCreatedBy() { return createdBy; }
    public void setCreatedBy(String createdBy) { this.createdBy = createdBy; }

    public String getQuestion() { return question; }
    public void setQuestion(String question) { this.question = question; }

    public boolean isAllowMultiple() { return allowMultiple; }
    public void setAllowMultiple(boolean allowMultiple) { this.allowMultiple = allowMultiple; }

    public List<PollOption> getOptions() { return options; }
    public void setOptions(List<PollOption> options) { this.options = options; }

    public boolean isClosed() { return closed; }
    public void setClosed(boolean closed) { this.closed = closed; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }

    public static class PollOption {
        private String id;
        private String text;
        private Set<String> voterIds = new HashSet<>();

        public PollOption() {}

        public PollOption(String id, String text) {
            this.id = id;
            this.text = text;
        }

        public String getId() { return id; }
        public void setId(String id) { this.id = id; }

        public String getText() { return text; }
        public void setText(String text) { this.text = text; }

        public Set<String> getVoterIds() { return voterIds; }
        public void setVoterIds(Set<String> voterIds) { this.voterIds = voterIds; }
    }
}
