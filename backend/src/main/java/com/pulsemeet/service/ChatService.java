package com.pulsemeet.service;

import com.pulsemeet.dto.chat.*;
import com.pulsemeet.exception.BadRequestException;
import com.pulsemeet.exception.ForbiddenException;
import com.pulsemeet.exception.ResourceNotFoundException;
import com.pulsemeet.mapper.ChatMapper;
import com.pulsemeet.model.*;
import com.pulsemeet.repository.ChatRepository;
import com.pulsemeet.repository.MessageRepository;
import com.pulsemeet.repository.UserRepository;
import com.pulsemeet.security.InputSanitizer;
import com.pulsemeet.websocket.RedisChatEvent;
import com.pulsemeet.websocket.RedisMessageRelay;
import com.pulsemeet.websocket.WsEvent;
import com.pulsemeet.websocket.WsEventType;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class ChatService {

    private static final int MAX_PINNED_MESSAGES = 10;

    private final ChatRepository chatRepository;
    private final UserRepository userRepository;
    private final MessageRepository messageRepository;
    private final UserService userService;
    private final ChatMapper chatMapper;
    private final InputSanitizer inputSanitizer;
    private final UnreadCounterService unreadCounterService;
    private final RedisMessageRelay redisMessageRelay;

    public ChatService(
            ChatRepository chatRepository,
            UserRepository userRepository,
            MessageRepository messageRepository,
            UserService userService,
            ChatMapper chatMapper,
            InputSanitizer inputSanitizer,
            UnreadCounterService unreadCounterService,
            RedisMessageRelay redisMessageRelay
    ) {
        this.chatRepository = chatRepository;
        this.userRepository = userRepository;
        this.messageRepository = messageRepository;
        this.userService = userService;
        this.chatMapper = chatMapper;
        this.inputSanitizer = inputSanitizer;
        this.unreadCounterService = unreadCounterService;
        this.redisMessageRelay = redisMessageRelay;
    }

    public ChatDto getOrCreateDirectChat(String currentUserId, String recipientId) {
        if (currentUserId.equals(recipientId)) {
            throw new BadRequestException("SELF_CHAT_NOT_ALLOWED", "Cannot start a direct chat with yourself");
        }

        User recipient = userService.getUserEntityById(recipientId);
        User currentUser = userService.getUserEntityById(currentUserId);

        String directKey = buildDirectKey(currentUserId, recipientId);
        Chat chat = chatRepository.findByDirectKey(directKey).orElseGet(() -> {
            Instant now = Instant.now();
            Chat newChat = new Chat();
            newChat.setType(ChatType.DIRECT);
            newChat.setDirectKey(directKey);
            newChat.setCreatedBy(currentUserId);
            newChat.setUpdatedAt(now);
            newChat.setMembers(new ArrayList<>(List.of(
                    new Chat.ChatMember(currentUserId, ChatRole.MEMBER, now),
                    new Chat.ChatMember(recipientId, ChatRole.MEMBER, now)
            )));
            try {
                return chatRepository.save(newChat);
            } catch (DuplicateKeyException ex) {
                return chatRepository.findByDirectKey(directKey)
                        .orElseThrow(() -> ex);
            }
        });

        Map<String, User> userMap = Map.of(
                currentUser.getId(), currentUser,
                recipient.getId(), recipient
        );
        long unread = unreadCounterService.getAllForUser(currentUserId).getOrDefault(chat.getId(), 0L);
        return chatMapper.toDto(chat, currentUserId, userMap, unread);
    }

    public ChatDto createGroupChat(String creatorId, CreateGroupChatRequest request) {
        String cleanName = inputSanitizer.sanitizePlainText(request.name());
        if (cleanName == null || cleanName.length() < 2) {
            throw new BadRequestException("INVALID_GROUP_NAME", "Group name must contain at least 2 valid characters");
        }

        String cleanAvatar = null;
        if (request.avatar() != null && !request.avatar().isBlank()) {
            cleanAvatar = inputSanitizer.sanitizeUrl(request.avatar());
            if (cleanAvatar == null) {
                throw new BadRequestException("INVALID_AVATAR_URL", "Avatar URL must be a valid http or https URL");
            }
        }

        Set<String> allMemberIds = new LinkedHashSet<>();
        allMemberIds.add(creatorId);
        allMemberIds.addAll(request.memberIds());

        Map<String, User> userMap = userRepository.findAllById(allMemberIds).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));
        if (userMap.size() != allMemberIds.size()) {
            throw new ResourceNotFoundException("USER_NOT_FOUND", "One or more selected members do not exist");
        }
        if (allMemberIds.size() < 2) {
            throw new BadRequestException("GROUP_TOO_SMALL", "A group chat requires at least 2 members");
        }

        Instant now = Instant.now();
        List<Chat.ChatMember> members = new ArrayList<>();
        for (String uid : allMemberIds) {
            ChatRole role = uid.equals(creatorId) ? ChatRole.ADMIN : ChatRole.MEMBER;
            members.add(new Chat.ChatMember(uid, role, now));
        }

        Chat group = new Chat();
        group.setType(ChatType.GROUP);
        group.setName(cleanName);
        group.setAvatar(cleanAvatar);
        group.setCreatedBy(creatorId);
        group.setMembers(members);
        group.setUpdatedAt(now);
        group = chatRepository.save(group);

        broadcastChatUpdated(group, new ArrayList<>(allMemberIds));
        return chatMapper.toDto(group, creatorId, userMap, 0L);
    }

    public ChatDto updateGroupChat(String chatId, String actorId, UpdateGroupChatRequest request) {
        Chat chat = requireGroupAdmin(chatId, actorId);

        if (request.name() != null) {
            String cleanName = inputSanitizer.sanitizePlainText(request.name());
            if (cleanName == null || cleanName.length() < 2) {
                throw new BadRequestException("INVALID_GROUP_NAME", "Group name must contain at least 2 valid characters");
            }
            chat.setName(cleanName);
        }

        if (request.avatar() != null) {
            if (request.avatar().isBlank()) {
                chat.setAvatar(null);
            } else {
                String cleanAvatar = inputSanitizer.sanitizeUrl(request.avatar());
                if (cleanAvatar == null) {
                    throw new BadRequestException("INVALID_AVATAR_URL", "Avatar URL must be a valid http or https URL");
                }
                chat.setAvatar(cleanAvatar);
            }
        }

        chat.setUpdatedAt(Instant.now());
        chat = chatRepository.save(chat);
        broadcastChatUpdated(chat, extractMemberIds(chat));
        return toDtoWithUsers(chat, actorId);
    }

    public ChatDto addMembers(String chatId, String actorId, AddGroupMembersRequest request) {
        Chat chat = requireGroupAdmin(chatId, actorId);
        Set<String> existingIds = chat.getMembers().stream()
                .map(Chat.ChatMember::getUserId)
                .collect(Collectors.toSet());

        List<String> candidateIds = request.memberIds().stream()
                .filter(id -> !existingIds.contains(id))
                .distinct()
                .toList();

        if (!candidateIds.isEmpty()) {
            List<User> foundUsers = userRepository.findAllById(candidateIds);
            if (foundUsers.size() != candidateIds.size()) {
                throw new ResourceNotFoundException("USER_NOT_FOUND", "One or more users do not exist");
            }
            Instant now = Instant.now();
            for (String uid : candidateIds) {
                chat.getMembers().add(new Chat.ChatMember(uid, ChatRole.MEMBER, now));
            }
            chat.setUpdatedAt(now);
            chat = chatRepository.save(chat);
            broadcastChatUpdated(chat, extractMemberIds(chat));
        }

        return toDtoWithUsers(chat, actorId);
    }

    public ChatDto removeMember(String chatId, String actorId, String targetUserId) {
        Chat chat = requireGroupAdmin(chatId, actorId);
        if (actorId.equals(targetUserId)) {
            throw new BadRequestException("USE_LEAVE_ENDPOINT", "Use leave group to remove yourself");
        }
        List<String> notifyIds = extractMemberIds(chat);
        boolean removed = chat.getMembers().removeIf(m -> m.getUserId().equals(targetUserId));
        if (!removed) {
            throw new ResourceNotFoundException("MEMBER_NOT_FOUND", "User is not a member of this group");
        }
        chat.setUpdatedAt(Instant.now());
        chat = chatRepository.save(chat);
        broadcastChatUpdated(chat, notifyIds);
        return toDtoWithUsers(chat, actorId);
    }

    public ChatDto updateMemberRole(String chatId, String actorId, String targetUserId, ChatRole newRole) {
        Chat chat = requireGroupAdmin(chatId, actorId);
        Chat.ChatMember target = chat.getMembers().stream()
                .filter(m -> m.getUserId().equals(targetUserId))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("MEMBER_NOT_FOUND", "User is not a member of this group"));

        if (target.getRole() == ChatRole.ADMIN && newRole == ChatRole.MEMBER) {
            long adminCount = chat.getMembers().stream().filter(m -> m.getRole() == ChatRole.ADMIN).count();
            if (adminCount <= 1) {
                throw new BadRequestException("LAST_ADMIN", "Cannot demote the last admin of the group");
            }
        }

        target.setRole(newRole);
        chat.setUpdatedAt(Instant.now());
        chat = chatRepository.save(chat);
        broadcastChatUpdated(chat, extractMemberIds(chat));
        return toDtoWithUsers(chat, actorId);
    }

    public void leaveGroup(String chatId, String actorId) {
        Chat chat = requireMembership(chatId, actorId);
        if (chat.getType() != ChatType.GROUP) {
            throw new BadRequestException("NOT_A_GROUP", "You can only leave group chats");
        }

        List<String> notifyIds = extractMemberIds(chat);
        chat.getMembers().removeIf(m -> m.getUserId().equals(actorId));
        unreadCounterService.reset(actorId, chatId);

        if (chat.getMembers().isEmpty()) {
            chatRepository.delete(chat);
            return;
        }

        boolean hasAdmin = chat.getMembers().stream().anyMatch(m -> m.getRole() == ChatRole.ADMIN);
        if (!hasAdmin) {
            chat.getMembers().get(0).setRole(ChatRole.ADMIN);
        }
        chat.setUpdatedAt(Instant.now());
        chat = chatRepository.save(chat);
        broadcastChatUpdated(chat, notifyIds);
    }

    public ChatDto muteChat(String chatId, String userId, boolean muted) {
        Chat chat = requireMembership(chatId, userId);
        chat.getMembers().stream()
                .filter(m -> m.getUserId().equals(userId))
                .findFirst()
                .ifPresent(m -> m.setMuted(muted));
        chat = chatRepository.save(chat);
        return toDtoWithUsers(chat, userId);
    }

    public ChatDto pinMessage(String chatId, String userId, String messageId) {
        Chat chat = requireMembership(chatId, userId);
        Message message = messageRepository.findById(messageId)
                .orElseThrow(() -> new ResourceNotFoundException("MESSAGE_NOT_FOUND", "Message not found"));
        if (!message.getChatId().equals(chatId) || message.isDeletedForEveryone()) {
            throw new BadRequestException("INVALID_PIN_TARGET", "Cannot pin this message");
        }
        if (chat.getPinnedMessageIds() == null) {
            chat.setPinnedMessageIds(new ArrayList<>());
        }
        if (!chat.getPinnedMessageIds().contains(messageId)) {
            if (chat.getPinnedMessageIds().size() >= MAX_PINNED_MESSAGES) {
                chat.getPinnedMessageIds().remove(0);
            }
            chat.getPinnedMessageIds().add(messageId);
            chat = chatRepository.save(chat);
            broadcastChatUpdated(chat, extractMemberIds(chat));
        }
        return toDtoWithUsers(chat, userId);
    }

    public ChatDto unpinMessage(String chatId, String userId, String messageId) {
        Chat chat = requireMembership(chatId, userId);
        if (chat.getPinnedMessageIds() != null && chat.getPinnedMessageIds().remove(messageId)) {
            chat = chatRepository.save(chat);
            broadcastChatUpdated(chat, extractMemberIds(chat));
        }
        return toDtoWithUsers(chat, userId);
    }

    public List<ChatDto> getUserChats(String currentUserId) {
        List<Chat> chats = chatRepository.findAllByMemberUserIdOrderByUpdatedAtDesc(currentUserId);
        if (chats.isEmpty()) {
            return List.of();
        }

        Set<String> userIds = chats.stream()
                .flatMap(chat -> chat.getMembers().stream())
                .map(Chat.ChatMember::getUserId)
                .collect(Collectors.toSet());

        Map<String, User> userMap = userRepository.findAllById(userIds).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));
        Map<String, Long> unreadMap = unreadCounterService.getAllForUser(currentUserId);

        return chats.stream()
                .map(chat -> chatMapper.toDto(chat, currentUserId, userMap, unreadMap.getOrDefault(chat.getId(), 0L)))
                .toList();
    }

    public ChatDto getChatById(String chatId, String currentUserId) {
        Chat chat = requireMembership(chatId, currentUserId);
        return toDtoWithUsers(chat, currentUserId);
    }

    public Chat requireMembership(String chatId, String userId) {
        Chat chat = chatRepository.findById(chatId)
                .orElseThrow(() -> new ResourceNotFoundException("CHAT_NOT_FOUND", "Chat not found"));

        boolean isMember = chat.getMembers().stream()
                .anyMatch(m -> m.getUserId().equals(userId));
        if (!isMember) {
            throw new ForbiddenException("NOT_CHAT_MEMBER", "You are not a member of this chat");
        }
        return chat;
    }

    public Chat requireGroupAdmin(String chatId, String userId) {
        Chat chat = requireMembership(chatId, userId);
        if (chat.getType() != ChatType.GROUP) {
            throw new BadRequestException("NOT_A_GROUP", "Operation is only valid on group chats");
        }
        boolean isAdmin = chat.getMembers().stream()
                .anyMatch(m -> m.getUserId().equals(userId) && m.getRole() == ChatRole.ADMIN);
        if (!isAdmin) {
            throw new ForbiddenException("ADMIN_REQUIRED", "Only group admins can perform this action");
        }
        return chat;
    }

    private ChatDto toDtoWithUsers(Chat chat, String viewerUserId) {
        Set<String> userIds = chat.getMembers().stream()
                .map(Chat.ChatMember::getUserId)
                .collect(Collectors.toSet());
        Map<String, User> userMap = userRepository.findAllById(userIds).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));
        long unread = unreadCounterService.getAllForUser(viewerUserId).getOrDefault(chat.getId(), 0L);
        return chatMapper.toDto(chat, viewerUserId, userMap, unread);
    }

    private void broadcastChatUpdated(Chat chat, List<String> recipientIds) {
        redisMessageRelay.publishEvent(new RedisChatEvent(
                WsEvent.of(WsEventType.CHAT_UPDATED, chat.getId(), Map.of("chatId", chat.getId())),
                recipientIds
        ));
    }

    private List<String> extractMemberIds(Chat chat) {
        return chat.getMembers().stream().map(Chat.ChatMember::getUserId).toList();
    }

    public static String buildDirectKey(String userIdA, String userIdB) {
        return userIdA.compareTo(userIdB) <= 0
                ? userIdA + ":" + userIdB
                : userIdB + ":" + userIdA;
    }
}
