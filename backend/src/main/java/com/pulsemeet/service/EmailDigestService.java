package com.pulsemeet.service;

import com.pulsemeet.model.Chat;
import com.pulsemeet.model.Message;
import com.pulsemeet.model.User;
import com.pulsemeet.repository.ChatRepository;
import com.pulsemeet.repository.UserRepository;
import com.pulsemeet.security.TokenHashUtil;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.*;

@Service
public class EmailDigestService {

    private final UserRepository userRepository;
    private final ChatRepository chatRepository;
    private final UnreadCounterService unreadCounterService;
    private final MongoTemplate mongoTemplate;
    private final MailService mailService;
    private final boolean digestEnabled;
    private final String backendPublicUrl;

    public EmailDigestService(
            UserRepository userRepository,
            ChatRepository chatRepository,
            UnreadCounterService unreadCounterService,
            MongoTemplate mongoTemplate,
            MailService mailService,
            @Value("${app.digest.enabled:true}") boolean digestEnabled,
            @Value("${app.digest.backend-public-url:http://localhost:8080}") String backendPublicUrl
    ) {
        this.userRepository = userRepository;
        this.chatRepository = chatRepository;
        this.unreadCounterService = unreadCounterService;
        this.mongoTemplate = mongoTemplate;
        this.mailService = mailService;
        this.digestEnabled = digestEnabled;
        this.backendPublicUrl = backendPublicUrl;
    }

    @Scheduled(fixedDelayString = "${app.digest.interval-ms:300000}")
    public void sendScheduledDigests() {
        if (!digestEnabled) {
            return;
        }
        List<User> users = userRepository.findAll();
        for (User user : users) {
            if (!user.isEmailVerified() || !user.isEmailDigestEnabled()) {
                continue;
            }
            processUserDigest(user);
        }
    }

    public boolean processUserDigest(User user) {
        Map<String, Long> unreadMap = unreadCounterService.getAllForUser(user.getId());
        if (unreadMap.isEmpty()) {
            return false;
        }

        List<Chat> chats = chatRepository.findAllByMemberUserIdOrderByUpdatedAtDesc(user.getId());
        Instant since = user.getLastDigestSentAt();

        StringBuilder digestBody = new StringBuilder();
        int totalMessagesIncluded = 0;

        for (Chat chat : chats) {
            long unreadCount = unreadMap.getOrDefault(chat.getId(), 0L);
            if (unreadCount <= 0) {
                continue;
            }
            boolean muted = chat.getMembers().stream()
                    .anyMatch(m -> m.getUserId().equals(user.getId()) && m.isMuted());
            if (muted) {
                continue;
            }

            Criteria criteria = Criteria.where("chatId").is(chat.getId())
                    .and("senderId").ne(user.getId())
                    .and("seenBy").ne(user.getId())
                    .and("deletedForEveryone").ne(true);
            if (since != null) {
                criteria = criteria.and("createdAt").gt(since);
            }

            Query query = Query.query(criteria)
                    .with(Sort.by(Sort.Direction.ASC, "createdAt"))
                    .limit(10);
            List<Message> unreadMessages = mongoTemplate.find(query, Message.class);
            if (unreadMessages.isEmpty()) {
                continue;
            }

            totalMessagesIncluded += unreadMessages.size();
            String label = chat.getName() != null ? chat.getName() : "Direct Chat";
            digestBody.append("\n[").append(label).append("]\n");
            for (Message msg : unreadMessages) {
                String line = (msg.getContent() != null && !msg.getContent().isBlank())
                        ? msg.getContent()
                        : "[Attachment]";
                digestBody.append("  - ").append(line).append("\n");
            }
        }

        if (totalMessagesIncluded == 0) {
            return false;
        }

        if (user.getDigestUnsubscribeToken() == null || user.getDigestUnsubscribeToken().isBlank()) {
            user.setDigestUnsubscribeToken(TokenHashUtil.generateOpaqueToken(24));
        }
        String unsubscribeUrl = backendPublicUrl
                + "/api/notifications/digest/unsubscribe?token="
                + user.getDigestUnsubscribeToken();

        String fullEmail = """
                Hello %s,

                You have %d unread message(s) waiting in PulseMeet:
                %s

                Unsubscribe from missed-message digests: %s
                """.formatted(user.getName(), totalMessagesIncluded, digestBody, unsubscribeUrl);

        mailService.sendUnreadDigest(
                user.getEmail(),
                "PulseMeet: You have " + totalMessagesIncluded + " unread message(s)",
                fullEmail
        );

        user.setLastDigestSentAt(Instant.now());
        userRepository.save(user);
        return true;
    }

    public boolean unsubscribeByToken(String token) {
        if (token == null || token.isBlank()) {
            return false;
        }
        Query query = Query.query(Criteria.where("digestUnsubscribeToken").is(token.trim()));
        User user = mongoTemplate.findOne(query, User.class);
        if (user == null) {
            return false;
        }
        user.setEmailDigestEnabled(false);
        userRepository.save(user);
        return true;
    }
}
