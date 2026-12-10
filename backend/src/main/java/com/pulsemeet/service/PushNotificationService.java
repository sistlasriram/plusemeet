package com.pulsemeet.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pulsemeet.model.Chat;
import com.pulsemeet.model.Message;
import com.pulsemeet.model.User;
import com.pulsemeet.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;

@Service
public class PushNotificationService {

    private static final Logger log = LoggerFactory.getLogger(PushNotificationService.class);

    private final UserRepository userRepository;
    private final ObjectMapper objectMapper;
    private final String fcmEndpoint;
    private final String fcmServerKey;
    private final HttpClient httpClient;

    public PushNotificationService(
            UserRepository userRepository,
            ObjectMapper objectMapper,
            @Value("${app.push.fcm-endpoint:}") String fcmEndpoint,
            @Value("${app.push.fcm-server-key:}") String fcmServerKey
    ) {
        this.userRepository = userRepository;
        this.objectMapper = objectMapper;
        this.fcmEndpoint = fcmEndpoint;
        this.fcmServerKey = fcmServerKey;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(3))
                .build();
    }

    public void registerToken(String userId, String token) {
        User user = userRepository.findById(userId).orElse(null);
        if (user == null || token == null || token.isBlank()) {
            return;
        }
        String trimmed = token.trim();
        if (!user.getFcmTokens().contains(trimmed)) {
            if (user.getFcmTokens().size() >= 10) {
                user.getFcmTokens().remove(0);
            }
            user.getFcmTokens().add(trimmed);
            userRepository.save(user);
        }
    }

    public void removeToken(String userId, String token) {
        User user = userRepository.findById(userId).orElse(null);
        if (user == null || token == null || token.isBlank()) {
            return;
        }
        if (user.getFcmTokens().remove(token.trim())) {
            userRepository.save(user);
        }
    }

    public void notifyNewMessage(Chat chat, User sender, Message message) {
        List<String> targetUserIds = chat.getMembers().stream()
                .filter(m -> !m.getUserId().equals(sender.getId()) && !m.isMuted())
                .map(Chat.ChatMember::getUserId)
                .toList();
        if (targetUserIds.isEmpty()) {
            return;
        }
        if (fcmEndpoint == null || fcmEndpoint.isBlank() || fcmServerKey == null || fcmServerKey.isBlank()) {
            return;
        }

        List<User> recipients = userRepository.findAllById(targetUserIds);
        String bodyPreview = message.getContent() != null && !message.getContent().isBlank()
                ? message.getContent()
                : "Sent an attachment";
        if (bodyPreview.length() > 120) {
            bodyPreview = bodyPreview.substring(0, 120) + "...";
        }

        for (User recipient : recipients) {
            for (String token : recipient.getFcmTokens()) {
                sendPushPayload(token, sender.getName(), bodyPreview, chat.getId());
            }
        }
    }

    private void sendPushPayload(String fcmToken, String title, String body, String chatId) {
        try {
            Map<String, Object> payload = Map.of(
                    "to", fcmToken,
                    "notification", Map.of("title", title, "body", body),
                    "data", Map.of("chatId", chatId, "url", "/?chatId=" + chatId)
            );
            HttpRequest request = HttpRequest.newBuilder(URI.create(fcmEndpoint))
                    .timeout(Duration.ofSeconds(3))
                    .header("Content-Type", "application/json")
                    .header("Authorization", "key=" + fcmServerKey)
                    .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(payload)))
                    .build();
            httpClient.sendAsync(request, HttpResponse.BodyHandlers.discarding());
        } catch (Exception ex) {
            log.debug("FCM push dispatch skipped: {}", ex.getMessage());
        }
    }
}
