package com.pulsemeet.service;

import com.pulsemeet.model.Chat;
import com.pulsemeet.model.ChatRole;
import com.pulsemeet.model.Message;
import com.pulsemeet.model.User;
import com.pulsemeet.repository.ChatRepository;
import com.pulsemeet.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EmailDigestServiceTest {

    @Mock private UserRepository userRepository;
    @Mock private ChatRepository chatRepository;
    @Mock private UnreadCounterService unreadCounterService;
    @Mock private MongoTemplate mongoTemplate;
    @Mock private MailService mailService;

    private EmailDigestService digestService;

    @BeforeEach
    void setUp() {
        digestService = new EmailDigestService(
                userRepository,
                chatRepository,
                unreadCounterService,
                mongoTemplate,
                mailService,
                true,
                "http://localhost:8080"
        );
    }

    @Test
    void processUserDigest_sendsBatchedEmailWithUnsubscribeLinkForUnmutedUnreadMessages() {
        User alice = new User();
        alice.setId("u1");
        alice.setName("Alice");
        alice.setEmail("alice@example.com");
        alice.setEmailVerified(true);
        alice.setEmailDigestEnabled(true);

        Chat unmuted = new Chat();
        unmuted.setId("c1");
        unmuted.setName("Product Chat");
        unmuted.setMembers(List.of(new Chat.ChatMember("u1", ChatRole.MEMBER, Instant.now())));

        Chat muted = new Chat();
        muted.setId("c2");
        muted.setName("Muted Chat");
        Chat.ChatMember mutedMember = new Chat.ChatMember("u1", ChatRole.MEMBER, Instant.now());
        mutedMember.setMuted(true);
        muted.setMembers(List.of(mutedMember));

        Message unreadMsg = new Message();
        unreadMsg.setId("m1");
        unreadMsg.setChatId("c1");
        unreadMsg.setSenderId("u2");
        unreadMsg.setContent("Can you review the PR?");

        when(unreadCounterService.getAllForUser("u1")).thenReturn(Map.of("c1", 1L, "c2", 3L));
        when(chatRepository.findAllByMemberUserIdOrderByUpdatedAtDesc("u1")).thenReturn(List.of(unmuted, muted));
        when(mongoTemplate.find(any(Query.class), eq(Message.class))).thenReturn(List.of(unreadMsg));

        boolean sent = digestService.processUserDigest(alice);

        assertThat(sent).isTrue();
        assertThat(alice.getDigestUnsubscribeToken()).isNotBlank();
        assertThat(alice.getLastDigestSentAt()).isNotNull();
        verify(mailService).sendUnreadDigest(
                eq("alice@example.com"),
                contains("1 unread"),
                argThat(body -> body.contains("Can you review the PR?")
                        && !body.contains("Muted Chat")
                        && body.contains("/api/notifications/digest/unsubscribe?token="))
        );
        verify(userRepository).save(alice);
    }

    @Test
    void unsubscribeByToken_disablesDigest() {
        User alice = new User();
        alice.setId("u1");
        alice.setEmailDigestEnabled(true);
        when(mongoTemplate.findOne(any(Query.class), eq(User.class))).thenReturn(alice);

        boolean ok = digestService.unsubscribeByToken("tok-123");

        assertThat(ok).isTrue();
        assertThat(alice.isEmailDigestEnabled()).isFalse();
        verify(userRepository).save(alice);
    }
}
