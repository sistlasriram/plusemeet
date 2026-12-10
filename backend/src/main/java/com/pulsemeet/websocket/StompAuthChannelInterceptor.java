package com.pulsemeet.websocket;

import com.pulsemeet.repository.ChatRepository;
import com.pulsemeet.security.CustomUserDetailsService;
import com.pulsemeet.security.JwtService;
import com.pulsemeet.security.UserPrincipal;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import org.springframework.http.HttpHeaders;
import org.springframework.lang.NonNull;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import java.security.Principal;
import java.util.Set;

@Component
public class StompAuthChannelInterceptor implements ChannelInterceptor {

    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtService jwtService;
    private final CustomUserDetailsService userDetailsService;
    private final ChatRepository chatRepository;

    public StompAuthChannelInterceptor(
            JwtService jwtService,
            CustomUserDetailsService userDetailsService,
            ChatRepository chatRepository
    ) {
        this.jwtService = jwtService;
        this.userDetailsService = userDetailsService;
        this.chatRepository = chatRepository;
    }

    @Override
    public Message<?> preSend(@NonNull Message<?> message, @NonNull MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null || accessor.getCommand() == null) {
            return message;
        }

        StompCommand command = accessor.getCommand();
        if (StompCommand.CONNECT.equals(command)) {
            authenticateConnect(accessor);
        } else if (StompCommand.SUBSCRIBE.equals(command)) {
            authorizeSubscribe(accessor);
        } else if (StompCommand.SEND.equals(command)) {
            authorizeSend(accessor);
        }
        return message;
    }

    private void authenticateConnect(StompHeaderAccessor accessor) {
        String authHeader = accessor.getFirstNativeHeader(HttpHeaders.AUTHORIZATION);
        if (authHeader == null) {
            authHeader = accessor.getFirstNativeHeader("authorization");
        }
        if (authHeader == null || !authHeader.startsWith(BEARER_PREFIX)) {
            throw new MessageDeliveryException("Missing Bearer token in STOMP CONNECT frame");
        }

        String token = authHeader.substring(BEARER_PREFIX.length()).trim();
        try {
            Claims claims = jwtService.parseAndValidate(token);
            String userId = claims.getSubject();
            UserPrincipal loaded = userDetailsService.loadUserById(userId);
            Set<String> roles = jwtService.extractRoles(claims);
            UserPrincipal principal = new UserPrincipal(
                    loaded.getId(),
                    loaded.getEmail(),
                    null,
                    loaded.isEmailVerified(),
                    roles
            );
            Authentication auth = new UsernamePasswordAuthenticationToken(
                    principal, null, principal.getAuthorities()) {
                @Override
                public String getName() {
                    return principal.getId();
                }
            };
            accessor.setUser(auth);
        } catch (JwtException | org.springframework.security.core.userdetails.UsernameNotFoundException ex) {
            throw new MessageDeliveryException("Invalid or expired JWT in STOMP CONNECT frame");
        }
    }

    private void authorizeSubscribe(StompHeaderAccessor accessor) {
        UserPrincipal principal = requireAuthenticatedPrincipal(accessor);
        String destination = accessor.getDestination();
        if (destination == null || destination.isBlank()) {
            throw new MessageDeliveryException("Subscription destination is required");
        }

        if ("/user/queue/messages".equals(destination)
                || "/user/queue/errors".equals(destination)
                || "/user/queue/events".equals(destination)) {
            return;
        }

        String userPrefix = "/user/" + principal.getId() + "/queue/";
        if (destination.startsWith(userPrefix)) {
            String queueName = destination.substring(userPrefix.length());
            if ("messages".equals(queueName) || "errors".equals(queueName) || "events".equals(queueName)) {
                return;
            }
        }

        if (destination.startsWith("/topic/chat.")) {
            String chatId = destination.substring("/topic/chat.".length());
            if (!chatId.isBlank() && chatRepository.existsByIdAndMemberUserId(chatId, principal.getId())) {
                return;
            }
        }

        throw new MessageDeliveryException("Unauthorized STOMP subscription: " + destination);
    }

    private void authorizeSend(StompHeaderAccessor accessor) {
        requireAuthenticatedPrincipal(accessor);
        String destination = accessor.getDestination();
        if (destination == null || !destination.startsWith("/app/")) {
            throw new MessageDeliveryException("Unauthorized STOMP send destination");
        }
    }

    private UserPrincipal requireAuthenticatedPrincipal(StompHeaderAccessor accessor) {
        Principal user = accessor.getUser();
        if (user instanceof Authentication auth && auth.getPrincipal() instanceof UserPrincipal principal) {
            return principal;
        }
        throw new MessageDeliveryException("Unauthenticated STOMP session");
    }
}
