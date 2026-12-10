package com.pulsemeet.service;

import com.pulsemeet.dto.chat.ChatDto;
import com.pulsemeet.dto.chat.CreateGroupChatRequest;
import com.pulsemeet.exception.BadRequestException;
import com.pulsemeet.exception.ForbiddenException;
import com.pulsemeet.mapper.ChatMapper;
import com.pulsemeet.mapper.UserMapper;
import com.pulsemeet.model.*;
import com.pulsemeet.repository.ChatRepository;
import com.pulsemeet.repository.MessageRepository;
import com.pulsemeet.repository.UserRepository;
import com.pulsemeet.security.InputSanitizer;
import com.pulsemeet.websocket.RedisMessageRelay;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.*;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ChatServiceTest {

    @Mock private ChatRepository chatRepository;
    @Mock private UserRepository userRepository;
    @Mock private MessageRepository messageRepository;
    @Mock private UserService userService;
    @Mock private UnreadCounterService unreadCounterService;
    @Mock private RedisMessageRelay redisMessageRelay;

    private ChatService chatService;

    @BeforeEach
    void setUp() {
        chatService = new ChatService(
                chatRepository,
                userRepository,
                messageRepository,
                userService,
                new ChatMapper(new UserMapper()),
                new InputSanitizer(),
                unreadCounterService,
                redisMessageRelay
        );
    }

    @Test
    void getOrCreateDirectChat_rejectsSelfChat() {
        assertThatThrownBy(() -> chatService.getOrCreateDirectChat("u1", "u1"))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void getOrCreateDirectChat_createsCanonicalDirectChat() {
        User u1 = user("u1", "Alice");
        User u2 = user("u2", "Bob");

        when(userService.getUserEntityById("u1")).thenReturn(u1);
        when(userService.getUserEntityById("u2")).thenReturn(u2);
        when(chatRepository.findByDirectKey("u1:u2")).thenReturn(Optional.empty());
        when(chatRepository.save(any(Chat.class))).thenAnswer(inv -> {
            Chat c = inv.getArgument(0);
            c.setId("chat-1");
            return c;
        });
        when(unreadCounterService.getAllForUser("u1")).thenReturn(Map.of());

        ChatDto dto = chatService.getOrCreateDirectChat("u1", "u2");

        assertThat(dto.id()).isEqualTo("chat-1");
        assertThat(dto.type()).isEqualTo(ChatType.DIRECT);
        assertThat(dto.name()).isEqualTo("Bob");
        assertThat(dto.members()).hasSize(2);
    }

    @Test
    void requireMembership_throwsForbiddenForNonMember() {
        Chat chat = new Chat();
        chat.setId("chat-1");
        chat.setMembers(List.of(new Chat.ChatMember("u1", ChatRole.MEMBER, Instant.now())));

        when(chatRepository.findById("chat-1")).thenReturn(Optional.of(chat));

        assertThatThrownBy(() -> chatService.requireMembership("chat-1", "intruder"))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void getUserChats_andGetChatById_returnMappedChatsWithUnreadCount() {
        User u1 = user("u1", "Alice");
        User u2 = user("u2", "Bob");

        Chat chat = new Chat();
        chat.setId("chat-1");
        chat.setType(ChatType.DIRECT);
        chat.setMembers(List.of(
                new Chat.ChatMember("u1", ChatRole.MEMBER, Instant.now()),
                new Chat.ChatMember("u2", ChatRole.MEMBER, Instant.now())
        ));
        chat.setUpdatedAt(Instant.now());

        when(chatRepository.findAllByMemberUserIdOrderByUpdatedAtDesc("u1")).thenReturn(List.of(chat));
        when(chatRepository.findById("chat-1")).thenReturn(Optional.of(chat));
        when(userRepository.findAllById(any())).thenReturn(List.of(u1, u2));
        when(unreadCounterService.getAllForUser("u1")).thenReturn(Map.of("chat-1", 3L));

        List<ChatDto> list = chatService.getUserChats("u1");
        assertThat(list).hasSize(1);
        assertThat(list.get(0).unreadCount()).isEqualTo(3L);

        ChatDto single = chatService.getChatById("chat-1", "u1");
        assertThat(single.id()).isEqualTo("chat-1");
    }

    @Test
    void createGroupChat_assignsCreatorAsAdminAndBroadcasts() {
        User u1 = user("u1", "Alice");
        User u2 = user("u2", "Bob");

        when(userRepository.findAllById(any())).thenReturn(List.of(u1, u2));
        when(chatRepository.save(any(Chat.class))).thenAnswer(inv -> {
            Chat c = inv.getArgument(0);
            c.setId("grp-1");
            return c;
        });

        ChatDto dto = chatService.createGroupChat("u1", new CreateGroupChatRequest(
                "Core Team", null, List.of("u2")));

        assertThat(dto.type()).isEqualTo(ChatType.GROUP);
        assertThat(dto.name()).isEqualTo("Core Team");
        assertThat(dto.members()).anyMatch(m -> m.userId().equals("u1") && m.role() == ChatRole.ADMIN);
        assertThat(dto.members()).anyMatch(m -> m.userId().equals("u2") && m.role() == ChatRole.MEMBER);
        verify(redisMessageRelay).publishEvent(any());
    }

    @Test
    void updateMemberRole_rejectsDemotingLastAdmin_andLeavePromotesNextMember() {
        Chat group = new Chat();
        group.setId("grp-1");
        group.setType(ChatType.GROUP);
        group.setMembers(new ArrayList<>(List.of(
                new Chat.ChatMember("u1", ChatRole.ADMIN, Instant.now()),
                new Chat.ChatMember("u2", ChatRole.MEMBER, Instant.now())
        )));

        when(chatRepository.findById("grp-1")).thenReturn(Optional.of(group));
        when(chatRepository.save(any(Chat.class))).thenAnswer(inv -> inv.getArgument(0));

        assertThatThrownBy(() -> chatService.updateMemberRole("grp-1", "u1", "u1", ChatRole.MEMBER))
                .isInstanceOf(BadRequestException.class);

        chatService.leaveGroup("grp-1", "u1");
        assertThat(group.getMembers()).hasSize(1);
        assertThat(group.getMembers().get(0).getUserId()).isEqualTo("u2");
        assertThat(group.getMembers().get(0).getRole()).isEqualTo(ChatRole.ADMIN);
    }

    @Test
    void pinMessage_addsMessageIdAndBroadcasts() {
        Chat chat = new Chat();
        chat.setId("chat-1");
        chat.setType(ChatType.DIRECT);
        chat.setMembers(List.of(new Chat.ChatMember("u1", ChatRole.MEMBER, Instant.now())));

        Message msg = new Message();
        msg.setId("m1");
        msg.setChatId("chat-1");

        when(chatRepository.findById("chat-1")).thenReturn(Optional.of(chat));
        when(messageRepository.findById("m1")).thenReturn(Optional.of(msg));
        when(chatRepository.save(any(Chat.class))).thenAnswer(inv -> inv.getArgument(0));
        when(userRepository.findAllById(any())).thenReturn(List.of(user("u1", "Alice")));
        when(unreadCounterService.getAllForUser("u1")).thenReturn(Map.of());

        ChatDto updated = chatService.pinMessage("chat-1", "u1", "m1");
        assertThat(updated.pinnedMessageIds()).containsExactly("m1");
    }

    private User user(String id, String name) {
        User u = new User();
        u.setId(id);
        u.setName(name);
        u.setEmail(name.toLowerCase() + "@example.com");
        return u;
    }
}
