package com.pulsemeet.websocket;

import com.pulsemeet.model.User;
import com.pulsemeet.repository.ChatRepository;
import com.pulsemeet.security.CustomUserDetailsService;
import com.pulsemeet.security.JwtService;
import com.pulsemeet.security.UserPrincipal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

import java.util.Set;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class StompAuthChannelInterceptorTest {

    @Mock private CustomUserDetailsService userDetailsService;
    @Mock private ChatRepository chatRepository;
    @Mock private MessageChannel channel;

    private JwtService jwtService;
    private StompAuthChannelInterceptor interceptor;

    @BeforeEach
    void setUp() {
        jwtService = new JwtService("test-jwt-secret-key-must-be-at-least-32-bytes-long", 900000L);
        interceptor = new StompAuthChannelInterceptor(jwtService, userDetailsService, chatRepository);
    }

    @Test
    void connect_rejectsMissingBearerToken() {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.CONNECT);
        Message<byte[]> msg = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

        assertThatThrownBy(() -> interceptor.preSend(msg, channel))
                .isInstanceOf(MessageDeliveryException.class);
    }

    @Test
    void connect_authenticatesValidJwt() {
        User user = new User();
        user.setId("u1");
        user.setEmail("alice@example.com");
        user.setName("Alice");
        user.setEmailVerified(true);
        user.setRoles(Set.of("ROLE_USER"));

        String token = jwtService.generateAccessToken(user);
        when(userDetailsService.loadUserById("u1")).thenReturn(UserPrincipal.from(user));

        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.CONNECT);
        accessor.setNativeHeader("Authorization", "Bearer " + token);
        accessor.setLeaveMutable(true);
        Message<byte[]> msg = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

        interceptor.preSend(msg, channel);

        assertThat(accessor.getUser()).isNotNull();
        assertThat(accessor.getUser().getName()).isEqualTo("u1");
    }

    @Test
    void subscribe_rejectsOtherUserQueueAndUnauthorizedChatTopic() {
        UserPrincipal principal = new UserPrincipal("u1", "alice@example.com", null, true, Set.of("ROLE_USER"));
        UsernamePasswordAuthenticationToken auth =
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());

        StompHeaderAccessor otherUserSub = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        otherUserSub.setUser(auth);
        otherUserSub.setDestination("/user/u2/queue/messages");
        Message<byte[]> msg1 = MessageBuilder.createMessage(new byte[0], otherUserSub.getMessageHeaders());

        assertThatThrownBy(() -> interceptor.preSend(msg1, channel))
                .isInstanceOf(MessageDeliveryException.class);

        when(chatRepository.existsByIdAndMemberUserId("chat-secret", "u1")).thenReturn(false);
        StompHeaderAccessor topicSub = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        topicSub.setUser(auth);
        topicSub.setDestination("/topic/chat.chat-secret");
        Message<byte[]> msg2 = MessageBuilder.createMessage(new byte[0], topicSub.getMessageHeaders());

        assertThatThrownBy(() -> interceptor.preSend(msg2, channel))
                .isInstanceOf(MessageDeliveryException.class);
    }
}
