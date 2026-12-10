package com.pulsemeet.service;

import com.pulsemeet.dto.chat.*;
import com.pulsemeet.dto.media.AttachmentDto;
import com.pulsemeet.exception.BadRequestException;
import com.pulsemeet.exception.ForbiddenException;
import com.pulsemeet.exception.ResourceNotFoundException;
import com.pulsemeet.mapper.MessageMapper;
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
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class MessageService {

    private static final int DEFAULT_PAGE_SIZE = 30;
    private static final int MAX_PAGE_SIZE = 100;

    private final MessageRepository messageRepository;
    private final ChatRepository chatRepository;
    private final UserRepository userRepository;
    private final ChatService chatService;
    private final UserService userService;
    private final MessageMapper messageMapper;
    private final InputSanitizer inputSanitizer;
    private final UnreadCounterService unreadCounterService;
    private final RedisMessageRelay redisMessageRelay;
    private final MongoTemplate mongoTemplate;
    private final LinkPreviewService linkPreviewService;
    private final PushNotificationService pushNotificationService;
    private final RateLimitService rateLimitService;
    private final SpamDetectionService spamDetectionService;

    public MessageService(
            MessageRepository messageRepository,
            ChatRepository chatRepository,
            UserRepository userRepository,
            ChatService chatService,
            UserService userService,
            MessageMapper messageMapper,
            InputSanitizer inputSanitizer,
            UnreadCounterService unreadCounterService,
            RedisMessageRelay redisMessageRelay,
            MongoTemplate mongoTemplate,
            LinkPreviewService linkPreviewService,
            PushNotificationService pushNotificationService,
            RateLimitService rateLimitService,
            SpamDetectionService spamDetectionService
    ) {
        this.messageRepository = messageRepository;
        this.chatRepository = chatRepository;
        this.userRepository = userRepository;
        this.chatService = chatService;
        this.userService = userService;
        this.messageMapper = messageMapper;
        this.inputSanitizer = inputSanitizer;
        this.unreadCounterService = unreadCounterService;
        this.redisMessageRelay = redisMessageRelay;
        this.mongoTemplate = mongoTemplate;
        this.linkPreviewService = linkPreviewService;
        this.pushNotificationService = pushNotificationService;
        this.rateLimitService = rateLimitService;
        this.spamDetectionService = spamDetectionService;
    }

    public MessagePageDto getChatMessages(String chatId, String viewerUserId, String cursor, Integer limit) {
        chatService.requireMembership(chatId, viewerUserId);

        int pageSize = limit == null ? DEFAULT_PAGE_SIZE : Math.min(Math.max(limit, 1), MAX_PAGE_SIZE);
        PageRequest pageable = PageRequest.of(0, pageSize + 1);

        List<Message> fetched;
        if (cursor == null || cursor.isBlank()) {
            fetched = messageRepository.findLatestByChatId(chatId, viewerUserId, pageable);
        } else {
            ParsedCursor parsed = parseCursor(cursor);
            fetched = messageRepository.findOlderByChatIdCursor(
                    chatId, viewerUserId, parsed.createdAt(), parsed.id(), pageable);
        }

        boolean hasMore = fetched.size() > pageSize;
        List<Message> pageSlice = hasMore ? new ArrayList<>(fetched.subList(0, pageSize)) : new ArrayList<>(fetched);

        String nextCursor = null;
        if (hasMore && !pageSlice.isEmpty()) {
            Message oldestInPage = pageSlice.get(pageSlice.size() - 1);
            nextCursor = encodeCursor(oldestInPage);
        }

        Collections.reverse(pageSlice);
        List<MessageDto> items = mapMessagesWithUsersAndReplies(pageSlice);
        return new MessagePageDto(items, nextCursor, hasMore);
    }

    public List<MessageDto> syncMissedMessages(String chatId, String viewerUserId, String afterMessageId, int limit) {
        chatService.requireMembership(chatId, viewerUserId);
        int boundedLimit = Math.min(Math.max(limit, 1), MAX_PAGE_SIZE);
        if (afterMessageId == null || afterMessageId.isBlank()) {
            return getChatMessages(chatId, viewerUserId, null, boundedLimit).items();
        }
        Message anchor = messageRepository.findById(afterMessageId)
                .orElseThrow(() -> new ResourceNotFoundException("MESSAGE_NOT_FOUND", "Anchor message not found"));
        if (!anchor.getChatId().equals(chatId)) {
            throw new BadRequestException("INVALID_ANCHOR", "Anchor message does not belong to this chat");
        }
        List<Message> missed = messageRepository.findMissedAfterCursor(
                chatId, viewerUserId, anchor.getCreatedAt(), anchor.getId(), PageRequest.of(0, boundedLimit));
        return mapMessagesWithUsersAndReplies(missed);
    }

    public List<MessageDto> getSharedMedia(String chatId, String viewerUserId, String tab, int limit) {
        chatService.requireMembership(chatId, viewerUserId);
        int boundedLimit = Math.min(Math.max(limit, 1), 100);
        String normalizedTab = tab != null ? tab.toUpperCase(Locale.ROOT) : "IMAGES";

        Criteria criteria = Criteria.where("chatId").is(chatId)
                .and("deletedForEveryone").ne(true)
                .and("deletedFor").ne(viewerUserId);

        switch (normalizedTab) {
            case "IMAGES" -> criteria = criteria.and("type").in(MessageType.IMAGE, MessageType.VIDEO);
            case "FILES" -> criteria = criteria.and("type").in(MessageType.FILE, MessageType.VOICE);
            case "LINKS" -> criteria = criteria.and("linkPreview").ne(null);
            default -> throw new BadRequestException("INVALID_MEDIA_TAB", "Tab must be IMAGES, FILES, or LINKS");
        }

        Query query = Query.query(criteria)
                .with(Sort.by(Sort.Direction.DESC, "createdAt"))
                .limit(boundedLimit);
        List<Message> results = mongoTemplate.find(query, Message.class);
        return mapMessagesWithUsersAndReplies(results);
    }

    public MessageDto sendMessage(String senderId, SendMessageRequest request) {
        rateLimitService.checkLimit("send_message", senderId, 30, 10);
        Chat chat = chatService.requireMembership(request.chatId(), senderId);
        User sender = userService.getUserEntityById(senderId);

        enforceDirectBlockRules(chat, sender);

        boolean encrypted = request.encrypted();
        if (encrypted && chat.getType() != ChatType.DIRECT) {
            throw new BadRequestException("E2EE_DIRECT_ONLY", "E2EE is supported for direct chats only");
        }

        String sanitizedContent = encrypted
                ? (request.content() != null ? request.content().trim() : "")
                : inputSanitizer.sanitizePlainText(request.content());
        List<AttachmentDto> reqAttachments = request.attachments() != null ? request.attachments() : List.of();
        boolean hasAttachments = !reqAttachments.isEmpty();

        if ((sanitizedContent == null || sanitizedContent.isBlank()) && !hasAttachments) {
            throw new BadRequestException("EMPTY_MESSAGE", "Message content or attachment is required");
        }
        if (sanitizedContent == null) {
            sanitizedContent = "";
        }

        spamDetectionService.validateMessage(senderId, sanitizedContent, encrypted);

        String clientMessageId = request.clientMessageId();
        if (clientMessageId != null && !clientMessageId.isBlank()) {
            clientMessageId = clientMessageId.trim();
            Optional<Message> existing = messageRepository.findByChatIdAndSenderIdAndClientMessageId(
                    chat.getId(), senderId, clientMessageId);
            if (existing.isPresent()) {
                return toSingleDto(existing.get(), sender);
            }
        } else {
            clientMessageId = null;
        }

        Message replyMsg = null;
        User replySender = null;
        if (request.replyToId() != null && !request.replyToId().isBlank()) {
            replyMsg = messageRepository.findById(request.replyToId())
                    .orElseThrow(() -> new ResourceNotFoundException("REPLY_NOT_FOUND", "Replied message not found"));
            if (!replyMsg.getChatId().equals(chat.getId())) {
                throw new BadRequestException("INVALID_REPLY", "Cannot reply to a message from another chat");
            }
            replySender = userRepository.findById(replyMsg.getSenderId()).orElse(null);
        }

        Set<String> memberIdSet = chat.getMembers().stream()
                .map(Chat.ChatMember::getUserId)
                .collect(Collectors.toSet());
        List<String> validMentions = request.mentions() == null
                ? List.of()
                : request.mentions().stream()
                    .filter(memberIdSet::contains)
                    .distinct()
                    .toList();

        List<Message.Attachment> mappedAttachments = reqAttachments.stream()
                .map(dto -> {
                    String safeUrl = sanitizeAttachmentUrl(dto.url());
                    Message.Attachment att = new Message.Attachment();
                    att.setUrl(safeUrl);
                    att.setFileName(inputSanitizer.sanitizePlainText(dto.fileName()));
                    att.setMimeType(inputSanitizer.sanitizePlainText(dto.mimeType()));
                    att.setSizeBytes(dto.sizeBytes());
                    att.setDurationSeconds(dto.durationSeconds());
                    return att;
                })
                .toList();

        MessageType resolvedType = resolveMessageType(request.type(), mappedAttachments);
        Message.LinkPreview linkPreview = null;
        if (!encrypted && resolvedType == MessageType.TEXT && !sanitizedContent.isBlank()) {
            linkPreview = linkPreviewService.extractAndFetchPreview(sanitizedContent);
        }

        Instant now = Instant.now();
        Message message = new Message();
        message.setChatId(chat.getId());
        message.setSenderId(senderId);
        message.setClientMessageId(clientMessageId);
        message.setType(resolvedType);
        message.setContent(sanitizedContent);
        message.setEncrypted(encrypted);
        message.setEncryptionIv(encrypted ? request.encryptionIv() : null);
        message.setAttachments(new ArrayList<>(mappedAttachments));
        message.setLinkPreview(linkPreview);
        message.setReplyToId(replyMsg != null ? replyMsg.getId() : null);
        message.setMentions(new ArrayList<>(validMentions));
        message.setDeliveredTo(new HashSet<>(Set.of(senderId)));
        message.setSeenBy(new HashSet<>(Set.of(senderId)));
        message.setCreatedAt(now);

        Message saved;
        try {
            saved = messageRepository.save(message);
        } catch (DuplicateKeyException ex) {
            if (clientMessageId != null) {
                Optional<Message> existing = messageRepository.findByChatIdAndSenderIdAndClientMessageId(
                        chat.getId(), senderId, clientMessageId);
                if (existing.isPresent()) {
                    return toSingleDto(existing.get(), sender);
                }
            }
            throw ex;
        }

        updateChatLastSnapshot(chat, saved, sender);

        List<String> recipientIds = chat.getMembers().stream()
                .map(Chat.ChatMember::getUserId)
                .toList();
        for (String memberId : recipientIds) {
            if (!memberId.equals(senderId)) {
                unreadCounterService.increment(memberId, chat.getId());
            }
        }

        MessageDto dto = messageMapper.toDto(saved, sender, replyMsg, replySender);
        redisMessageRelay.publish(new RedisChatEvent(dto, WsEvent.of(WsEventType.MESSAGE_CREATED, chat.getId(), dto), recipientIds));
        pushNotificationService.notifyNewMessage(chat, sender, saved);

        List<String> mentionTargets = validMentions.stream()
                .filter(uid -> !uid.equals(senderId))
                .toList();
        if (!mentionTargets.isEmpty()) {
            redisMessageRelay.publishEvent(new RedisChatEvent(
                    WsEvent.of(WsEventType.MENTION_NOTIFICATION, chat.getId(), Map.of(
                            "chatId", chat.getId(),
                            "messageId", saved.getId(),
                            "senderId", senderId,
                            "senderName", sender.getName(),
                            "preview", truncatePreview(sanitizedContent)
                    )),
                    mentionTargets
            ));
        }

        return dto;
    }

    public MessageDto editMessage(String messageId, String actorId, EditMessageRequest request) {
        Message message = messageRepository.findById(messageId)
                .orElseThrow(() -> new ResourceNotFoundException("MESSAGE_NOT_FOUND", "Message not found"));
        Chat chat = chatService.requireMembership(message.getChatId(), actorId);

        if (!message.getSenderId().equals(actorId)) {
            throw new ForbiddenException("NOT_MESSAGE_SENDER", "You can only edit your own messages");
        }
        if (message.isDeletedForEveryone()) {
            throw new BadRequestException("MESSAGE_DELETED", "Cannot edit a deleted message");
        }

        String sanitized = inputSanitizer.sanitizePlainText(request.content());
        if (sanitized == null || sanitized.isBlank()) {
            throw new BadRequestException("EMPTY_MESSAGE", "Message content cannot be empty");
        }

        message.setContent(sanitized);
        message.setEditedAt(Instant.now());
        message = messageRepository.save(message);

        if (chat.getLastMessageSnapshot() != null
                && message.getId().equals(chat.getLastMessageSnapshot().getMessageId())) {
            chat.getLastMessageSnapshot().setContentPreview(truncatePreview(sanitized));
            chatRepository.save(chat);
        }

        User sender = userService.getUserEntityById(actorId);
        MessageDto dto = toSingleDto(message, sender);
        redisMessageRelay.publishEvent(new RedisChatEvent(
                WsEvent.of(WsEventType.MESSAGE_UPDATED, chat.getId(), dto),
                extractMemberIds(chat)
        ));
        return dto;
    }

    public void deleteForMe(String messageId, String actorId) {
        Message message = messageRepository.findById(messageId)
                .orElseThrow(() -> new ResourceNotFoundException("MESSAGE_NOT_FOUND", "Message not found"));
        chatService.requireMembership(message.getChatId(), actorId);

        if (message.getDeletedFor() == null) {
            message.setDeletedFor(new HashSet<>());
        }
        if (message.getDeletedFor().add(actorId)) {
            messageRepository.save(message);
        }
    }

    public MessageDto deleteForEveryone(String messageId, String actorId) {
        Message message = messageRepository.findById(messageId)
                .orElseThrow(() -> new ResourceNotFoundException("MESSAGE_NOT_FOUND", "Message not found"));
        Chat chat = chatService.requireMembership(message.getChatId(), actorId);

        boolean isSender = message.getSenderId().equals(actorId);
        boolean isGroupAdmin = chat.getType() == ChatType.GROUP && chat.getMembers().stream()
                .anyMatch(m -> m.getUserId().equals(actorId) && m.getRole() == ChatRole.ADMIN);

        if (!isSender && !isGroupAdmin) {
            throw new ForbiddenException("DELETE_FORBIDDEN", "Only the sender or a group admin can delete for everyone");
        }

        message.setDeletedForEveryone(true);
        message.setContent("");
        message.setAttachments(new ArrayList<>());
        message.setLinkPreview(null);
        message.setEditedAt(Instant.now());
        message = messageRepository.save(message);

        if (chat.getLastMessageSnapshot() != null
                && message.getId().equals(chat.getLastMessageSnapshot().getMessageId())) {
            chat.getLastMessageSnapshot().setContentPreview("This message was deleted");
            chatRepository.save(chat);
        }

        User sender = userRepository.findById(message.getSenderId()).orElse(null);
        MessageDto dto = toSingleDto(message, sender);
        redisMessageRelay.publishEvent(new RedisChatEvent(
                WsEvent.of(WsEventType.MESSAGE_DELETED, chat.getId(), dto),
                extractMemberIds(chat)
        ));
        return dto;
    }

    public MessageDto toggleReaction(String messageId, String actorId, String rawEmoji) {
        Message message = messageRepository.findById(messageId)
                .orElseThrow(() -> new ResourceNotFoundException("MESSAGE_NOT_FOUND", "Message not found"));
        Chat chat = chatService.requireMembership(message.getChatId(), actorId);
        if (message.isDeletedForEveryone()) {
            throw new BadRequestException("MESSAGE_DELETED", "Cannot react to a deleted message");
        }

        String emoji = inputSanitizer.sanitizePlainText(rawEmoji);
        if (emoji == null || emoji.isBlank()) {
            throw new BadRequestException("INVALID_EMOJI", "Emoji is required");
        }

        if (message.getReactions() == null) {
            message.setReactions(new ArrayList<>());
        }

        Optional<Message.Reaction> existingOpt = message.getReactions().stream()
                .filter(r -> emoji.equals(r.getEmoji()))
                .findFirst();

        if (existingOpt.isPresent()) {
            Message.Reaction reaction = existingOpt.get();
            if (!reaction.getUserIds().remove(actorId)) {
                reaction.getUserIds().add(actorId);
            }
            if (reaction.getUserIds().isEmpty()) {
                message.getReactions().remove(reaction);
            }
        } else {
            Message.Reaction reaction = new Message.Reaction();
            reaction.setEmoji(emoji);
            reaction.setUserIds(new HashSet<>(Set.of(actorId)));
            message.getReactions().add(reaction);
        }

        message = messageRepository.save(message);
        User sender = userRepository.findById(message.getSenderId()).orElse(null);
        MessageDto dto = toSingleDto(message, sender);
        redisMessageRelay.publishEvent(new RedisChatEvent(
                WsEvent.of(WsEventType.MESSAGE_REACTION, chat.getId(), dto),
                extractMemberIds(chat)
        ));
        return dto;
    }

    public List<MessageDto> forwardMessage(String messageId, String actorId, List<String> targetChatIds) {
        Message source = messageRepository.findById(messageId)
                .orElseThrow(() -> new ResourceNotFoundException("MESSAGE_NOT_FOUND", "Message not found"));
        chatService.requireMembership(source.getChatId(), actorId);
        if (source.isDeletedForEveryone()) {
            throw new BadRequestException("MESSAGE_DELETED", "Cannot forward a deleted message");
        }

        User sender = userService.getUserEntityById(actorId);
        String originalSenderId = source.getForwardedFrom() != null ? source.getForwardedFrom() : source.getSenderId();

        List<MessageDto> forwarded = new ArrayList<>();
        for (String targetChatId : targetChatIds.stream().distinct().toList()) {
            Chat targetChat = chatService.requireMembership(targetChatId, actorId);
            enforceDirectBlockRules(targetChat, sender);

            Instant now = Instant.now();
            Message copy = new Message();
            copy.setChatId(targetChatId);
            copy.setSenderId(actorId);
            copy.setType(source.getType());
            copy.setContent(source.getContent());
            copy.setAttachments(source.getAttachments() != null ? new ArrayList<>(source.getAttachments()) : new ArrayList<>());
            copy.setLinkPreview(source.getLinkPreview());
            copy.setForwardedFrom(originalSenderId);
            copy.setDeliveredTo(new HashSet<>(Set.of(actorId)));
            copy.setSeenBy(new HashSet<>(Set.of(actorId)));
            copy.setCreatedAt(now);
            copy = messageRepository.save(copy);

            updateChatLastSnapshot(targetChat, copy, sender);

            List<String> recipients = extractMemberIds(targetChat);
            for (String uid : recipients) {
                if (!uid.equals(actorId)) {
                    unreadCounterService.increment(uid, targetChatId);
                }
            }

            MessageDto dto = messageMapper.toDto(copy, sender);
            redisMessageRelay.publish(new RedisChatEvent(
                    dto,
                    WsEvent.of(WsEventType.MESSAGE_CREATED, targetChatId, dto),
                    recipients
            ));
            forwarded.add(dto);
        }
        return forwarded;
    }

    public void markDelivered(String chatId, String messageId, String userId) {
        Chat chat = chatService.requireMembership(chatId, userId);
        Message target = messageRepository.findById(messageId)
                .orElseThrow(() -> new ResourceNotFoundException("MESSAGE_NOT_FOUND", "Message not found"));
        if (!target.getChatId().equals(chatId)) {
            throw new BadRequestException("INVALID_MESSAGE", "Message does not belong to this chat");
        }

        Query query = Query.query(Criteria.where("chatId").is(chatId)
                .and("createdAt").lte(target.getCreatedAt())
                .and("senderId").ne(userId)
                .and("deliveredTo").ne(userId));
        mongoTemplate.updateMulti(query, new Update().addToSet("deliveredTo", userId), Message.class);

        redisMessageRelay.publishEvent(new RedisChatEvent(
                WsEvent.of(WsEventType.MESSAGE_DELIVERED, chatId, Map.of(
                        "chatId", chatId,
                        "messageId", messageId,
                        "userId", userId
                )),
                extractMemberIds(chat)
        ));
    }

    public void markSeen(String chatId, String lastReadMessageId, String userId) {
        Chat chat = chatService.requireMembership(chatId, userId);
        Message target = messageRepository.findById(lastReadMessageId)
                .orElseThrow(() -> new ResourceNotFoundException("MESSAGE_NOT_FOUND", "Message not found"));
        if (!target.getChatId().equals(chatId)) {
            throw new BadRequestException("INVALID_MESSAGE", "Message does not belong to this chat");
        }

        Query query = Query.query(Criteria.where("chatId").is(chatId)
                .and("createdAt").lte(target.getCreatedAt())
                .and("senderId").ne(userId)
                .and("seenBy").ne(userId));
        Update update = new Update().addToSet("deliveredTo", userId).addToSet("seenBy", userId);
        mongoTemplate.updateMulti(query, update, Message.class);

        chat.getMembers().stream()
                .filter(m -> m.getUserId().equals(userId))
                .findFirst()
                .ifPresent(m -> m.setLastReadMessageId(lastReadMessageId));
        chatRepository.save(chat);
        unreadCounterService.reset(userId, chatId);

        redisMessageRelay.publishEvent(new RedisChatEvent(
                WsEvent.of(WsEventType.MESSAGE_SEEN, chatId, Map.of(
                        "chatId", chatId,
                        "lastReadMessageId", lastReadMessageId,
                        "userId", userId
                )),
                extractMemberIds(chat)
        ));
    }

    private String sanitizeAttachmentUrl(String rawUrl) {
        if (rawUrl != null && rawUrl.startsWith("/api/media/files/")) {
            return rawUrl;
        }
        String sanitized = inputSanitizer.sanitizeUrl(rawUrl);
        if (sanitized == null) {
            throw new BadRequestException("INVALID_ATTACHMENT_URL", "Invalid attachment URL");
        }
        return sanitized;
    }

    private MessageType resolveMessageType(MessageType requested, List<Message.Attachment> attachments) {
        if (requested != null) {
            return requested;
        }
        if (attachments.isEmpty()) {
            return MessageType.TEXT;
        }
        String mime = attachments.get(0).getMimeType();
        if (mime != null) {
            if (mime.startsWith("image/")) return MessageType.IMAGE;
            if (mime.startsWith("video/")) return MessageType.VIDEO;
            if (mime.startsWith("audio/")) return MessageType.VOICE;
        }
        return MessageType.FILE;
    }

    private void enforceDirectBlockRules(Chat chat, User sender) {
        if (chat.getType() != ChatType.DIRECT) {
            return;
        }
        String peerId = chat.getMembers().stream()
                .map(Chat.ChatMember::getUserId)
                .filter(id -> !id.equals(sender.getId()))
                .findFirst()
                .orElse(null);
        if (peerId == null) {
            return;
        }
        if (sender.getBlockedUserIds() != null && sender.getBlockedUserIds().contains(peerId)) {
            throw new ForbiddenException("USER_BLOCKED", "Unblock this user before sending messages");
        }
        User peer = userRepository.findById(peerId).orElse(null);
        if (peer != null && peer.getBlockedUserIds() != null && peer.getBlockedUserIds().contains(sender.getId())) {
            throw new ForbiddenException("BLOCKED_BY_USER", "You cannot send messages to this user");
        }
    }

    private void updateChatLastSnapshot(Chat chat, Message saved, User sender) {
        String preview = saved.isEncrypted()
                ? "[Encrypted message]"
                : (saved.getContent() != null && !saved.getContent().isBlank())
                ? truncatePreview(saved.getContent())
                : "[" + saved.getType().name() + "]";
        chat.setLastMessageSnapshot(new Chat.LastMessageSnapshot(
                saved.getId(),
                sender.getId(),
                sender.getName(),
                saved.getType(),
                preview,
                saved.getCreatedAt()
        ));
        chat.setUpdatedAt(saved.getCreatedAt());
        chatRepository.save(chat);
    }

    private List<MessageDto> mapMessagesWithUsersAndReplies(List<Message> messages) {
        if (messages.isEmpty()) {
            return List.of();
        }
        Set<String> replyIds = messages.stream()
                .map(Message::getReplyToId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<String, Message> replyMap = replyIds.isEmpty()
                ? Map.of()
                : messageRepository.findAllById(replyIds).stream()
                    .collect(Collectors.toMap(Message::getId, Function.identity()));

        Set<String> userIds = new HashSet<>();
        messages.forEach(m -> userIds.add(m.getSenderId()));
        replyMap.values().forEach(r -> userIds.add(r.getSenderId()));

        Map<String, User> userMap = userRepository.findAllById(userIds).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));

        return messages.stream()
                .map(m -> messageMapper.toDto(m, userMap, replyMap))
                .toList();
    }

    private MessageDto toSingleDto(Message message, User sender) {
        Message replyMsg = null;
        User replySender = null;
        if (message.getReplyToId() != null) {
            replyMsg = messageRepository.findById(message.getReplyToId()).orElse(null);
            if (replyMsg != null) {
                replySender = userRepository.findById(replyMsg.getSenderId()).orElse(null);
            }
        }
        return messageMapper.toDto(message, sender, replyMsg, replySender);
    }

    private List<String> extractMemberIds(Chat chat) {
        return chat.getMembers().stream().map(Chat.ChatMember::getUserId).toList();
    }

    private String truncatePreview(String content) {
        if (content == null) return "";
        return content.length() > 120 ? content.substring(0, 120) + "..." : content;
    }

    private String encodeCursor(Message message) {
        return message.getCreatedAt().toEpochMilli() + "_" + message.getId();
    }

    private ParsedCursor parseCursor(String cursor) {
        String[] parts = cursor.split("_", 2);
        if (parts.length != 2 || parts[1].isBlank()) {
            throw new BadRequestException("INVALID_CURSOR", "Invalid pagination cursor");
        }
        try {
            long epochMillis = Long.parseLong(parts[0]);
            return new ParsedCursor(Instant.ofEpochMilli(epochMillis), parts[1]);
        } catch (NumberFormatException ex) {
            throw new BadRequestException("INVALID_CURSOR", "Invalid pagination cursor timestamp");
        }
    }

    private record ParsedCursor(Instant createdAt, String id) {}
}
