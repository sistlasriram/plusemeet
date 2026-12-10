package com.pulsemeet.service;

import com.pulsemeet.dto.chat.*;
import com.pulsemeet.dto.media.AttachmentDto;
import com.pulsemeet.exception.BadRequestException;
import com.pulsemeet.exception.ForbiddenException;
import com.pulsemeet.mapper.MessageMapper;
import com.pulsemeet.model.*;
import com.pulsemeet.repository.ChatRepository;
import com.pulsemeet.repository.MessageRepository;
import com.pulsemeet.repository.UserRepository;
import com.pulsemeet.security.InputSanitizer;
import com.pulsemeet.websocket.RedisChatEvent;
import com.pulsemeet.websocket.RedisMessageRelay;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.core.MongoTemplate;

import java.time.Instant;
import java.util.*;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MessageServiceTest {

    @Mock private MessageRepository messageRepository;
    @Mock private ChatRepository chatRepository;
    @Mock private UserRepository userRepository;
    @Mock private ChatService chatService;
    @Mock private UserService userService;
    @Mock private UnreadCounterService unreadCounterService;
    @Mock private RedisMessageRelay redisMessageRelay;
    @Mock private MongoTemplate mongoTemplate;
    @Mock private LinkPreviewService linkPreviewService;
    @Mock private PushNotificationService pushNotificationService;
    @Mock private RateLimitService rateLimitService;
    @Mock private SpamDetectionService spamDetectionService;

    private MessageService messageService;

    @BeforeEach
    void setUp() {
        messageService = new MessageService(
                messageRepository,
                chatRepository,
                userRepository,
                chatService,
                userService,
                new MessageMapper(),
                new InputSanitizer(),
                unreadCounterService,
                redisMessageRelay,
                mongoTemplate,
                linkPreviewService,
                pushNotificationService,
                rateLimitService,
                spamDetectionService
        );
    }

    @Test
    void sendMessage_sanitizesXssPersistsIncrementsUnreadAndPublishesToRedis() {
        Chat chat = new Chat();
        chat.setId("chat-1");
        chat.setType(ChatType.DIRECT);
        chat.setMembers(List.of(
                new Chat.ChatMember("u1", ChatRole.MEMBER, Instant.now()),
                new Chat.ChatMember("u2", ChatRole.MEMBER, Instant.now())
        ));
        User sender = new User();
        sender.setId("u1");
        sender.setName("Alice");

        User recipient = new User();
        recipient.setId("u2");

        when(chatService.requireMembership("chat-1", "u1")).thenReturn(chat);
        when(userService.getUserEntityById("u1")).thenReturn(sender);
        when(userRepository.findById("u2")).thenReturn(Optional.of(recipient));
        when(messageRepository.findByChatIdAndSenderIdAndClientMessageId("chat-1", "u1", "cid-1"))
                .thenReturn(Optional.empty());
        when(messageRepository.save(any(Message.class))).thenAnswer(inv -> {
            Message m = inv.getArgument(0);
            m.setId("msg-1");
            return m;
        });

        MessageDto dto = messageService.sendMessage("u1", new SendMessageRequest(
                "chat-1", "<script>alert(1)</script>Hello Bob!", MessageType.TEXT, "cid-1", null, List.of("u2"), null, false, null));

        assertThat(dto.content()).isEqualTo("Hello Bob!");
        assertThat(dto.id()).isEqualTo("msg-1");
        assertThat(dto.mentions()).containsExactly("u2");

        verify(unreadCounterService).increment("u2", "chat-1");
        verify(unreadCounterService, never()).increment("u1", "chat-1");

        ArgumentCaptor<RedisChatEvent> eventCaptor = ArgumentCaptor.forClass(RedisChatEvent.class);
        verify(redisMessageRelay).publish(eventCaptor.capture());
        assertThat(eventCaptor.getValue().recipientUserIds()).containsExactlyInAnyOrder("u1", "u2");
        verify(redisMessageRelay).publishEvent(any()); // Mention notification
        verify(chatRepository).save(chat);
    }

    @Test
    void sendMessage_rejectsWhenSenderOrRecipientBlocked() {
        Chat chat = new Chat();
        chat.setId("chat-1");
        chat.setType(ChatType.DIRECT);
        chat.setMembers(List.of(
                new Chat.ChatMember("u1", ChatRole.MEMBER, Instant.now()),
                new Chat.ChatMember("u2", ChatRole.MEMBER, Instant.now())
        ));
        User sender = new User();
        sender.setId("u1");
        sender.setBlockedUserIds(Set.of("u2"));

        when(chatService.requireMembership("chat-1", "u1")).thenReturn(chat);
        when(userService.getUserEntityById("u1")).thenReturn(sender);

        assertThatThrownBy(() -> messageService.sendMessage("u1", new SendMessageRequest(
                "chat-1", "Hey", MessageType.TEXT, null, null, null, null, false, null)))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void sendMessage_returnsExistingOnDuplicateClientMessageId() {
        Chat chat = new Chat();
        chat.setId("chat-1");
        chat.setType(ChatType.GROUP);
        User sender = new User();
        sender.setId("u1");
        sender.setName("Alice");

        Message existing = new Message();
        existing.setId("msg-existing");
        existing.setChatId("chat-1");
        existing.setSenderId("u1");
        existing.setClientMessageId("cid-1");
        existing.setContent("Hello");
        existing.setCreatedAt(Instant.now());

        when(chatService.requireMembership("chat-1", "u1")).thenReturn(chat);
        when(userService.getUserEntityById("u1")).thenReturn(sender);
        when(messageRepository.findByChatIdAndSenderIdAndClientMessageId("chat-1", "u1", "cid-1"))
                .thenReturn(Optional.of(existing));

        MessageDto dto = messageService.sendMessage("u1", new SendMessageRequest(
                "chat-1", "Hello", MessageType.TEXT, "cid-1", null, null, null, false, null));

        assertThat(dto.id()).isEqualTo("msg-existing");
        verify(messageRepository, never()).save(any());
        verify(redisMessageRelay, never()).publish(any());
    }

    @Test
    void editDeleteAndReact_updateMessageAndBroadcast() {
        Chat chat = new Chat();
        chat.setId("chat-1");
        chat.setType(ChatType.GROUP);
        chat.setMembers(List.of(
                new Chat.ChatMember("u1", ChatRole.MEMBER, Instant.now()),
                new Chat.ChatMember("u2", ChatRole.ADMIN, Instant.now())
        ));

        Message msg = new Message();
        msg.setId("m1");
        msg.setChatId("chat-1");
        msg.setSenderId("u1");
        msg.setContent("Original");
        msg.setCreatedAt(Instant.now());

        User u1 = new User();
        u1.setId("u1");
        u1.setName("Alice");

        when(messageRepository.findById("m1")).thenReturn(Optional.of(msg));
        when(chatService.requireMembership("chat-1", "u1")).thenReturn(chat);
        when(chatService.requireMembership("chat-1", "u2")).thenReturn(chat);
        when(userService.getUserEntityById("u1")).thenReturn(u1);
        when(userRepository.findById("u1")).thenReturn(Optional.of(u1));
        when(messageRepository.save(any(Message.class))).thenAnswer(inv -> inv.getArgument(0));

        MessageDto edited = messageService.editMessage("m1", "u1", new EditMessageRequest("Edited text"));
        assertThat(edited.content()).isEqualTo("Edited text");
        assertThat(edited.editedAt()).isNotNull();

        MessageDto reacted = messageService.toggleReaction("m1", "u2", "👍");
        assertThat(reacted.reactions()).hasSize(1);
        assertThat(reacted.reactions().get(0).userIds()).containsExactly("u2");

        MessageDto toggledOff = messageService.toggleReaction("m1", "u2", "👍");
        assertThat(toggledOff.reactions()).isEmpty();

        MessageDto deleted = messageService.deleteForEveryone("m1", "u2");
        assertThat(deleted.deletedForEveryone()).isTrue();
        assertThat(deleted.content()).isEmpty();
    }

    @Test
    void markSeen_updatesMongoResetsUnreadAndBroadcasts() {
        Chat chat = new Chat();
        chat.setId("chat-1");
        chat.setMembers(List.of(new Chat.ChatMember("u2", ChatRole.MEMBER, Instant.now())));

        Message target = new Message();
        target.setId("m1");
        target.setChatId("chat-1");
        target.setCreatedAt(Instant.now());

        when(chatService.requireMembership("chat-1", "u2")).thenReturn(chat);
        when(messageRepository.findById("m1")).thenReturn(Optional.of(target));

        messageService.markSeen("chat-1", "m1", "u2");

        verify(mongoTemplate).updateMulti(any(), any(), eq(Message.class));
        verify(unreadCounterService).reset("u2", "chat-1");
        verify(redisMessageRelay).publishEvent(any());
    }

    @Test
    void forwardAndSyncMissed_deliverAndReturnMessages() {
        Chat sourceChat = new Chat();
        sourceChat.setId("c1");
        sourceChat.setType(ChatType.GROUP);
        sourceChat.setMembers(List.of(new Chat.ChatMember("u1", ChatRole.MEMBER, Instant.now())));

        Chat targetChat = new Chat();
        targetChat.setId("c2");
        targetChat.setType(ChatType.GROUP);
        targetChat.setMembers(List.of(
                new Chat.ChatMember("u1", ChatRole.MEMBER, Instant.now()),
                new Chat.ChatMember("u2", ChatRole.MEMBER, Instant.now())
        ));

        Message source = new Message();
        source.setId("m1");
        source.setChatId("c1");
        source.setSenderId("u2");
        source.setContent("Important update");
        source.setCreatedAt(Instant.ofEpochMilli(1000));

        User u1 = new User();
        u1.setId("u1");
        u1.setName("Alice");

        when(messageRepository.findById("m1")).thenReturn(Optional.of(source));
        when(chatService.requireMembership("c1", "u1")).thenReturn(sourceChat);
        when(chatService.requireMembership("c2", "u1")).thenReturn(targetChat);
        when(userService.getUserEntityById("u1")).thenReturn(u1);
        when(messageRepository.save(any(Message.class))).thenAnswer(inv -> {
            Message m = inv.getArgument(0);
            m.setId("m2");
            return m;
        });

        List<MessageDto> forwarded = messageService.forwardMessage("m1", "u1", List.of("c2"));
        assertThat(forwarded).hasSize(1);
        assertThat(forwarded.get(0).forwardedFrom()).isEqualTo("u2");

        when(messageRepository.findMissedAfterCursor(eq("c1"), eq("u1"), any(), eq("m1"), any()))
                .thenReturn(List.of(source));
        List<MessageDto> synced = messageService.syncMissedMessages("c1", "u1", "m1", 50);
        assertThat(synced).hasSize(1);
    }

    @Test
    void sendMessage_withAttachmentResolvesImageTypeAndSharedMediaQueriesMongo() {
        Chat chat = new Chat();
        chat.setId("chat-1");
        chat.setType(ChatType.GROUP);
        chat.setMembers(List.of(new Chat.ChatMember("u1", ChatRole.MEMBER, Instant.now())));

        User u1 = new User();
        u1.setId("u1");
        u1.setName("Alice");

        when(chatService.requireMembership("chat-1", "u1")).thenReturn(chat);
        when(userService.getUserEntityById("u1")).thenReturn(u1);
        when(messageRepository.save(any(Message.class))).thenAnswer(inv -> {
            Message m = inv.getArgument(0);
            m.setId("img-1");
            return m;
        });

        AttachmentDto att = new AttachmentDto(
                "/api/media/files/12345678?exp=9999999999&sig=abc&name=pic.png",
                "pic.png",
                "image/png",
                1024,
                null
        );
        MessageDto dto = messageService.sendMessage("u1", new SendMessageRequest(
                "chat-1", "", null, null, null, null, List.of(att), false, null));

        assertThat(dto.type()).isEqualTo(MessageType.IMAGE);
        assertThat(dto.attachments()).hasSize(1);
        verify(pushNotificationService).notifyNewMessage(eq(chat), eq(u1), any(Message.class));

        when(mongoTemplate.find(any(), eq(Message.class))).thenReturn(List.of());
        assertThat(messageService.getSharedMedia("chat-1", "u1", "IMAGES", 20)).isEmpty();
    }

    @Test
    void getChatMessages_returnsCursorPaginatedChronologicalPage() {
        when(chatService.requireMembership("chat-1", "u1")).thenReturn(new Chat());

        Message m3 = new Message();
        m3.setId("m3");
        m3.setChatId("chat-1");
        m3.setSenderId("u1");
        m3.setContent("third");
        m3.setCreatedAt(Instant.ofEpochMilli(3000));

        Message m2 = new Message();
        m2.setId("m2");
        m2.setChatId("chat-1");
        m2.setSenderId("u2");
        m2.setContent("second");
        m2.setCreatedAt(Instant.ofEpochMilli(2000));

        Message m1 = new Message();
        m1.setId("m1");
        m1.setChatId("chat-1");
        m1.setSenderId("u1");
        m1.setContent("first");
        m1.setCreatedAt(Instant.ofEpochMilli(1000));

        when(messageRepository.findLatestByChatId(eq("chat-1"), eq("u1"), any(Pageable.class)))
                .thenReturn(List.of(m3, m2, m1));
        when(userRepository.findAllById(any())).thenReturn(List.of());

        MessagePageDto page = messageService.getChatMessages("chat-1", "u1", null, 2);

        assertThat(page.hasMore()).isTrue();
        assertThat(page.nextCursor()).isEqualTo("2000_m2");
        assertThat(page.items()).extracting(MessageDto::id).containsExactly("m2", "m3");
    }

    @Test
    void getChatMessages_rejectsInvalidCursor() {
        when(chatService.requireMembership("chat-1", "u1")).thenReturn(new Chat());

        assertThatThrownBy(() -> messageService.getChatMessages("chat-1", "u1", "bad-cursor", 20))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void sendMessage_preservesCiphertextAndSkipsLinkPreviewWhenEncrypted() {
        Chat chat = new Chat();
        chat.setId("chat-1");
        chat.setType(ChatType.DIRECT);
        chat.setMembers(List.of(
                new Chat.ChatMember("u1", ChatRole.MEMBER, Instant.now()),
                new Chat.ChatMember("u2", ChatRole.MEMBER, Instant.now())
        ));
        User u1 = new User();
        u1.setId("u1");
        u1.setName("Alice");
        User u2 = new User();
        u2.setId("u2");

        when(chatService.requireMembership("chat-1", "u1")).thenReturn(chat);
        when(userService.getUserEntityById("u1")).thenReturn(u1);
        when(userRepository.findById("u2")).thenReturn(Optional.of(u2));
        when(messageRepository.save(any(Message.class))).thenAnswer(inv -> {
            Message m = inv.getArgument(0);
            m.setId("enc-1");
            return m;
        });

        MessageDto dto = messageService.sendMessage("u1", new SendMessageRequest(
                "chat-1", "base64ciphertext==", MessageType.TEXT, "cid-e2ee", null, null, null, true, "iv-base64=="));

        assertThat(dto.encrypted()).isTrue();
        assertThat(dto.encryptionIv()).isEqualTo("iv-base64==");
        assertThat(dto.content()).isEqualTo("base64ciphertext==");
        assertThat(chat.getLastMessageSnapshot().getContentPreview()).isEqualTo("[Encrypted message]");
        verify(rateLimitService).checkLimit(eq("send_message"), eq("u1"), anyInt(), anyInt());
        verify(spamDetectionService).validateMessage("u1", "base64ciphertext==", true);
        verifyNoInteractions(linkPreviewService);
    }
}
