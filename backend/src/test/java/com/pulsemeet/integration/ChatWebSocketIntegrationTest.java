package com.pulsemeet.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pulsemeet.dto.auth.AuthResponse;
import com.pulsemeet.dto.auth.LoginRequest;
import com.pulsemeet.dto.auth.RefreshTokenRequest;
import com.pulsemeet.dto.chat.ChatDto;
import com.pulsemeet.dto.chat.CreateDirectChatRequest;
import com.pulsemeet.dto.chat.MessageDto;
import com.pulsemeet.dto.chat.MessagePageDto;
import com.pulsemeet.dto.chat.SendMessageRequest;
import com.pulsemeet.model.MessageType;
import com.pulsemeet.model.User;
import com.pulsemeet.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.*;
import org.springframework.messaging.converter.MappingJackson2MessageConverter;
import org.springframework.messaging.simp.stomp.*;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.MongoDBContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.lang.reflect.Type;
import java.util.Set;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

@Testcontainers(disabledWithoutDocker = true)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ChatWebSocketIntegrationTest {

    @Container
    static final MongoDBContainer MONGO = new MongoDBContainer("mongo:7.0");

    @Container
    static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7.2-alpine")
            .withExposedPorts(6379);

    @DynamicPropertySource
    static void registerProps(DynamicPropertyRegistry registry) {
        registry.add("spring.data.mongodb.uri", MONGO::getReplicaSetUrl);
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
    }

    @LocalServerPort
    private int port;

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private ObjectMapper objectMapper;

    private User alice;
    private User bob;

    @BeforeEach
    void setupUsers() {
        userRepository.deleteAll();

        alice = new User();
        alice.setName("Alice");
        alice.setEmail("alice@test.local");
        alice.setPasswordHash(passwordEncoder.encode("Password123!"));
        alice.setEmailVerified(true);
        alice.setRoles(Set.of("ROLE_USER"));
        alice = userRepository.save(alice);

        bob = new User();
        bob.setName("Bob");
        bob.setEmail("bob@test.local");
        bob.setPasswordHash(passwordEncoder.encode("Password123!"));
        bob.setEmailVerified(true);
        bob.setRoles(Set.of("ROLE_USER"));
        bob = userRepository.save(bob);
    }

    @Test
    void twoUsersExchangeMessagesOverStompAndHistoryIsCursorPaginated() throws Exception {
        AuthResponse aliceAuth = login("alice@test.local", "Password123!");
        AuthResponse bobAuth = login("bob@test.local", "Password123!");

        // Verify refresh rotation & reuse detection
        ResponseEntity<AuthResponse> refreshed = restTemplate.postForEntity(
                "/api/auth/refresh",
                new RefreshTokenRequest(aliceAuth.refreshToken()),
                AuthResponse.class
        );
        assertThat(refreshed.getStatusCode()).isEqualTo(HttpStatus.OK);
        String aliceAccess = refreshed.getBody().accessToken();

        ResponseEntity<String> reused = restTemplate.postForEntity(
                "/api/auth/refresh",
                new RefreshTokenRequest(aliceAuth.refreshToken()),
                String.class
        );
        assertThat(reused.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);

        // Create direct chat
        HttpHeaders aliceHeaders = new HttpHeaders();
        aliceHeaders.setBearerAuth(aliceAccess);
        ResponseEntity<ChatDto> chatResp = restTemplate.exchange(
                "/api/chats/direct",
                HttpMethod.POST,
                new HttpEntity<>(new CreateDirectChatRequest(bob.getId()), aliceHeaders),
                ChatDto.class
        );
        assertThat(chatResp.getStatusCode()).isEqualTo(HttpStatus.OK);
        String chatId = chatResp.getBody().id();

        WebSocketStompClient stompClient = createStompClient();
        String wsUrl = "ws://localhost:" + port + "/ws-native";

        BlockingQueue<MessageDto> aliceInbox = new LinkedBlockingQueue<>();
        BlockingQueue<MessageDto> bobInbox = new LinkedBlockingQueue<>();

        StompSession aliceSession = connectStomp(stompClient, wsUrl, aliceAccess);
        StompSession bobSession = connectStomp(stompClient, wsUrl, bobAuth.accessToken());

        aliceSession.subscribe("/user/queue/messages", frameHandler(aliceInbox));
        bobSession.subscribe("/user/queue/messages", frameHandler(bobInbox));

        // Send 3 messages sequentially over STOMP (awaiting delivery so Mongo timestamps preserve send order)
        aliceSession.send("/app/chat.send", new SendMessageRequest(chatId, "Hello Bob 1", MessageType.TEXT, "c1", null, null, null, false, null));
        MessageDto b1 = bobInbox.poll(5, TimeUnit.SECONDS);
        assertThat(b1).isNotNull();
        assertThat(aliceInbox.poll(5, TimeUnit.SECONDS)).isNotNull();

        aliceSession.send("/app/chat.send", new SendMessageRequest(chatId, "Hello Bob 2", MessageType.TEXT, "c2", null, null, null, false, null));
        MessageDto b2 = bobInbox.poll(5, TimeUnit.SECONDS);
        assertThat(b2).isNotNull();
        assertThat(aliceInbox.poll(5, TimeUnit.SECONDS)).isNotNull();

        bobSession.send("/app/chat.send", new SendMessageRequest(chatId, "Hi Alice 3", MessageType.TEXT, "c3", null, null, null, false, null));
        MessageDto b3 = bobInbox.poll(5, TimeUnit.SECONDS);
        assertThat(b3).isNotNull();
        assertThat(aliceInbox.poll(5, TimeUnit.SECONDS)).isNotNull();

        // Cursor-paginated REST history (limit=2 -> page 1 has 2 latest, page 2 has 1 oldest)
        ResponseEntity<MessagePageDto> page1 = restTemplate.exchange(
                "/api/chats/" + chatId + "/messages?limit=2",
                HttpMethod.GET,
                new HttpEntity<>(aliceHeaders),
                MessagePageDto.class
        );
        assertThat(page1.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(page1.getBody().hasMore()).isTrue();
        assertThat(page1.getBody().items()).hasSize(2);

        ResponseEntity<MessagePageDto> page2 = restTemplate.exchange(
                "/api/chats/" + chatId + "/messages?limit=2&cursor=" + page1.getBody().nextCursor(),
                HttpMethod.GET,
                new HttpEntity<>(aliceHeaders),
                MessagePageDto.class
        );
        assertThat(page2.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(page2.getBody().hasMore()).isFalse();
        assertThat(page2.getBody().items()).hasSize(1);
        assertThat(page2.getBody().items().get(0).content()).isEqualTo("Hello Bob 1");

        aliceSession.disconnect();
        bobSession.disconnect();
    }

    private AuthResponse login(String email, String password) {
        ResponseEntity<AuthResponse> resp = restTemplate.postForEntity(
                "/api/auth/login",
                new LoginRequest(email, password),
                AuthResponse.class
        );
        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        return resp.getBody();
    }

    private WebSocketStompClient createStompClient() {
        WebSocketStompClient client = new WebSocketStompClient(new StandardWebSocketClient());
        MappingJackson2MessageConverter converter = new MappingJackson2MessageConverter();
        converter.setObjectMapper(objectMapper);
        client.setMessageConverter(converter);
        return client;
    }

    private StompSession connectStomp(WebSocketStompClient client, String url, String jwt) throws Exception {
        StompHeaders connectHeaders = new StompHeaders();
        connectHeaders.add("Authorization", "Bearer " + jwt);
        return client.connectAsync(
                url,
                new WebSocketHttpHeaders(),
                connectHeaders,
                new StompSessionHandlerAdapter() {}
        ).get(5, TimeUnit.SECONDS);
    }

    private StompFrameHandler frameHandler(BlockingQueue<MessageDto> queue) {
        return new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return MessageDto.class;
            }

            @Override
            public void handleFrame(StompHeaders headers, Object payload) {
                if (payload instanceof MessageDto msg) {
                    queue.offer(msg);
                }
            }
        };
    }
}
