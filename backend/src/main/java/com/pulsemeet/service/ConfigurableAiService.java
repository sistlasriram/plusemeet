package com.pulsemeet.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pulsemeet.dto.ai.AiResponses;
import com.pulsemeet.dto.chat.MessageDto;
import com.pulsemeet.exception.TooManyRequestsException;
import com.pulsemeet.security.TokenHashUtil;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDate;
import java.util.*;

@Service
public class ConfigurableAiService implements AiService {

    private static final Duration AI_CACHE_TTL = Duration.ofMinutes(15);

    private final MessageService messageService;
    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;
    private final String apiUrl;
    private final String apiKey;
    private final String model;
    private final int dailyQuota;

    @Autowired
    public ConfigurableAiService(
            MessageService messageService,
            StringRedisTemplate redisTemplate,
            ObjectMapper objectMapper,
            @Value("${app.ai.api-url:}") String apiUrl,
            @Value("${app.ai.api-key:}") String apiKey,
            @Value("${app.ai.model:gpt-4o-mini}") String model,
            @Value("${app.ai.daily-quota:50}") int dailyQuota
    ) {
        this(
                messageService,
                redisTemplate,
                objectMapper,
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).build(),
                apiUrl,
                apiKey,
                model,
                dailyQuota
        );
    }

    ConfigurableAiService(
            MessageService messageService,
            StringRedisTemplate redisTemplate,
            ObjectMapper objectMapper,
            HttpClient httpClient,
            String apiUrl,
            String apiKey,
            String model,
            int dailyQuota
    ) {
        this.messageService = messageService;
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
        this.httpClient = httpClient;
        this.apiUrl = apiUrl != null ? apiUrl.trim() : "";
        this.apiKey = apiKey != null ? apiKey.trim() : "";
        this.model = model;
        this.dailyQuota = dailyQuota;
    }

    @Override
    public AiResponses summarizeChat(String userId, String chatId, int messageLimit) {
        int limit = Math.min(Math.max(messageLimit, 5), 50);
        List<MessageDto> messages = messageService.getChatMessages(chatId, userId, null, limit).items();
        String transcript = messages.stream()
                .filter(m -> !m.deletedForEveryone() && !m.encrypted() && m.content() != null && !m.content().isBlank())
                .map(m -> m.senderName() + ": " + m.content())
                .reduce((a, b) -> a + "\n" + b)
                .orElse("");

        if (transcript.isBlank()) {
            return new AiResponses("No plaintext messages available to summarize.", List.of(), false, getRemainingQuota(userId));
        }

        String cacheKey = "ai:cache:sum:" + TokenHashUtil.sha256Hex(chatId + ":" + transcript);
        AiResponses cached = readCache(cacheKey, userId);
        if (cached != null) return cached;

        long remaining = consumeQuota(userId);
        String summary = callLlmOrFallback(
                "Summarize the following chat conversation concisely in 3 bullet points:",
                transcript,
                () -> buildFallbackSummary(messages)
        );
        AiResponses resp = new AiResponses(summary, List.of(), false, remaining);
        writeCache(cacheKey, resp);
        return resp;
    }

    @Override
    public AiResponses suggestSmartReplies(String userId, String chatId) {
        List<MessageDto> messages = messageService.getChatMessages(chatId, userId, null, 8).items();
        String lastText = messages.stream()
                .filter(m -> !m.deletedForEveryone() && !m.encrypted() && m.content() != null && !m.content().isBlank())
                .reduce((first, second) -> second)
                .map(MessageDto::content)
                .orElse("");

        if (lastText.isBlank()) {
            return new AiResponses("", List.of("Sounds good!", "Got it, thanks!", "Let's check shortly."), false, getRemainingQuota(userId));
        }

        String cacheKey = "ai:cache:rep:" + TokenHashUtil.sha256Hex(chatId + ":" + lastText);
        AiResponses cached = readCache(cacheKey, userId);
        if (cached != null) return cached;

        long remaining = consumeQuota(userId);
        String llmRaw = callLlmOrFallback(
                "Return 3 short natural chat reply suggestions separated by | for this message:",
                lastText,
                () -> buildFallbackReplies(lastText)
        );
        List<String> replies = Arrays.stream(llmRaw.split("\\|"))
                .map(String::trim)
                .filter(s -> !s.isBlank())
                .limit(3)
                .toList();
        AiResponses resp = new AiResponses("", replies, false, remaining);
        writeCache(cacheKey, resp);
        return resp;
    }

    @Override
    public AiResponses translateMessage(String userId, String text, String targetLanguage) {
        String cacheKey = "ai:cache:tr:" + TokenHashUtil.sha256Hex(targetLanguage + ":" + text);
        AiResponses cached = readCache(cacheKey, userId);
        if (cached != null) return cached;

        long remaining = consumeQuota(userId);
        String translated = callLlmOrFallback(
                "Translate the following message into " + targetLanguage + " (output only the translation):",
                text,
                () -> "[" + targetLanguage + " translation]: " + text
        );
        AiResponses resp = new AiResponses(translated, List.of(), false, remaining);
        writeCache(cacheKey, resp);
        return resp;
    }

    @Override
    public AiResponses generateMeetingNotes(String userId, String meetingCode, String transcript) {
        String cacheKey = "ai:cache:notes:" + TokenHashUtil.sha256Hex(meetingCode + ":" + transcript);
        AiResponses cached = readCache(cacheKey, userId);
        if (cached != null) return cached;

        long remaining = consumeQuota(userId);
        String notes = callLlmOrFallback(
                "Generate concise meeting notes with Key Decisions and Action Items from this transcript:",
                transcript,
                () -> buildFallbackMeetingNotes(meetingCode, transcript)
        );
        AiResponses resp = new AiResponses(notes, List.of(), false, remaining);
        writeCache(cacheKey, resp);
        return resp;
    }

    private String callLlmOrFallback(String systemPrompt, String userContent, java.util.function.Supplier<String> fallback) {
        if (apiUrl.isBlank() || apiKey.isBlank()) {
            return fallback.get();
        }
        try {
            Map<String, Object> body = Map.of(
                    "model", model,
                    "messages", List.of(
                            Map.of("role", "system", "content", systemPrompt),
                            Map.of("role", "user", "content", userContent)
                    ),
                    "temperature", 0.3
            );
            HttpRequest request = HttpRequest.newBuilder(URI.create(apiUrl))
                    .timeout(Duration.ofSeconds(8))
                    .header("Content-Type", "application/json")
                    .header("Authorization", "Bearer " + apiKey)
                    .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(body)))
                    .build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() >= 200 && response.statusCode() < 300) {
                JsonNode root = objectMapper.readTree(response.body());
                String content = root.path("choices").path(0).path("message").path("content").asText();
                if (content != null && !content.isBlank()) {
                    return content.trim();
                }
            }
        } catch (Exception ignored) {
            // Fall back cleanly if external LLM times out or fails
        }
        return fallback.get();
    }

    private long consumeQuota(String userId) {
        String key = quotaKey(userId);
        Long used = redisTemplate.opsForValue().increment(key);
        if (used != null && used == 1L) {
            redisTemplate.expire(key, Duration.ofDays(1));
        }
        if (used != null && used > dailyQuota) {
            throw new TooManyRequestsException("AI_QUOTA_EXCEEDED", "Daily AI request quota exceeded");
        }
        return Math.max(0, dailyQuota - (used != null ? used : 0));
    }

    private long getRemainingQuota(String userId) {
        String val = redisTemplate.opsForValue().get(quotaKey(userId));
        long used = val != null ? Long.parseLong(val) : 0L;
        return Math.max(0, dailyQuota - used);
    }

    private String quotaKey(String userId) {
        return "ai:quota:" + userId + ":" + LocalDate.now();
    }

    private AiResponses readCache(String cacheKey, String userId) {
        try {
            String json = redisTemplate.opsForValue().get(cacheKey);
            if (json == null) return null;
            AiResponses parsed = objectMapper.readValue(json, AiResponses.class);
            return new AiResponses(parsed.result(), parsed.suggestions(), true, getRemainingQuota(userId));
        } catch (Exception e) {
            return null;
        }
    }

    private void writeCache(String cacheKey, AiResponses resp) {
        try {
            redisTemplate.opsForValue().set(cacheKey, objectMapper.writeValueAsString(resp), AI_CACHE_TTL);
        } catch (Exception ignored) {
            // Ignore cache errors
        }
    }

    private String buildFallbackSummary(List<MessageDto> messages) {
        List<MessageDto> plain = messages.stream()
                .filter(m -> !m.deletedForEveryone() && !m.encrypted() && m.content() != null && !m.content().isBlank())
                .toList();
        int count = plain.size();
        Set<String> participants = new LinkedHashSet<>();
        plain.forEach(m -> participants.add(m.senderName()));
        String latest = plain.isEmpty() ? "" : plain.get(plain.size() - 1).content();
        return "• " + count + " recent message(s) from " + String.join(", ", participants) + "\n"
                + "• Latest topic: " + (latest.length() > 120 ? latest.substring(0, 120) + "..." : latest);
    }

    private String buildFallbackReplies(String lastText) {
        String lower = lastText.toLowerCase(Locale.ROOT);
        if (lower.contains("?")) {
            return "Yes, sounds good! | Let me check and get back to you. | Can we discuss on a quick call?";
        }
        if (lower.contains("thanks") || lower.contains("thank you")) {
            return "You're welcome! | Happy to help! | Anytime!";
        }
        return "Got it, thanks! | Sounds great! | On it right now.";
    }

    private String buildFallbackMeetingNotes(String meetingCode, String transcript) {
        String[] lines = Arrays.stream(transcript.split("\\r?\\n"))
                .map(String::trim)
                .filter(s -> !s.isBlank())
                .toArray(String[]::new);
        StringBuilder sb = new StringBuilder("Meeting Notes (" + meetingCode + ")\nKey Points:\n");
        for (int i = 0; i < Math.min(lines.length, 5); i++) {
            sb.append("• ").append(lines[i]).append("\n");
        }
        return sb.toString().trim();
    }
}
