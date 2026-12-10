package com.pulsemeet.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pulsemeet.dto.ai.AiResponses;
import com.pulsemeet.dto.chat.MessageDto;
import com.pulsemeet.dto.chat.MessagePageDto;
import com.pulsemeet.exception.TooManyRequestsException;
import com.pulsemeet.model.MessageType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.net.http.HttpClient;
import java.time.Instant;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ConfigurableAiServiceTest {

    @Mock private MessageService messageService;
    @Mock private StringRedisTemplate redisTemplate;
    @Mock private ValueOperations<String, String> valueOps;
    @Mock private HttpClient httpClient;

    private ConfigurableAiService aiService;

    @BeforeEach
    void setUp() {
        aiService = new ConfigurableAiService(
                messageService,
                redisTemplate,
                new ObjectMapper(),
                httpClient,
                "",
                "",
                "gpt-4o-mini",
                10
        );
    }

    @Test
    void summarizeChat_skipsEncryptedMessagesAndUsesDeterministicFallback() {
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.get(anyString())).thenReturn(null);
        when(valueOps.increment(anyString())).thenReturn(1L);

        MessageDto plain = new MessageDto("m1", "c1", "u1", "Alice", null, null,
                MessageType.TEXT, "Deploy at 5pm", List.of(), null, false, null, null,
                null, null, null, List.of(), List.of(), Set.of("u1"), Set.of("u1"),
                null, false, Instant.now());
        MessageDto encrypted = new MessageDto("m2", "c1", "u2", "Bob", null, null,
                MessageType.TEXT, "ciphertext==", List.of(), null, true, "iv==", null,
                null, null, null, List.of(), List.of(), Set.of("u2"), Set.of("u2"),
                null, false, Instant.now());

        when(messageService.getChatMessages("c1", "u1", null, 20))
                .thenReturn(new MessagePageDto(List.of(plain, encrypted), null, false));

        AiResponses res = aiService.summarizeChat("u1", "c1", 20);
        assertThat(res.result()).contains("1 recent message(s)").contains("Alice").doesNotContain("ciphertext==");
        assertThat(res.cached()).isFalse();
        assertThat(res.remainingQuota()).isEqualTo(9);
    }

    @Test
    void translateMessage_returnsCachedResponseWithoutConsumingQuota() throws Exception {
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        String cachedJson = new ObjectMapper().writeValueAsString(new AiResponses("Hola", List.of(), false, 8));
        when(valueOps.get(startsWith("ai:cache:tr:"))).thenReturn(cachedJson);
        when(valueOps.get(startsWith("ai:quota:"))).thenReturn("2");

        AiResponses res = aiService.translateMessage("u1", "Hello", "Spanish");
        assertThat(res.result()).isEqualTo("Hola");
        assertThat(res.cached()).isTrue();
        assertThat(res.remainingQuota()).isEqualTo(8);
        verify(valueOps, never()).increment(anyString());
    }

    @Test
    void suggestSmartReplies_throwsWhenDailyQuotaExceeded() {
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.get(anyString())).thenReturn(null);
        when(valueOps.increment(anyString())).thenReturn(11L);

        MessageDto question = new MessageDto("m1", "c1", "u2", "Bob", null, null,
                MessageType.TEXT, "Are we still meeting?", List.of(), null, false, null, null,
                null, null, null, List.of(), List.of(), Set.of("u2"), Set.of("u2"),
                null, false, Instant.now());
        when(messageService.getChatMessages("c1", "u1", null, 8))
                .thenReturn(new MessagePageDto(List.of(question), null, false));

        assertThatThrownBy(() -> aiService.suggestSmartReplies("u1", "c1"))
                .isInstanceOf(TooManyRequestsException.class);
    }
}
