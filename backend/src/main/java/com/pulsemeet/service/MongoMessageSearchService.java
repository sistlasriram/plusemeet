package com.pulsemeet.service;

import com.pulsemeet.dto.chat.MessageDto;
import com.pulsemeet.mapper.MessageMapper;
import com.pulsemeet.model.Chat;
import com.pulsemeet.model.Message;
import com.pulsemeet.model.User;
import com.pulsemeet.repository.ChatRepository;
import com.pulsemeet.repository.UserRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.TextCriteria;
import org.springframework.data.mongodb.core.query.TextQuery;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class MongoMessageSearchService implements MessageSearchService {

    private final MongoTemplate mongoTemplate;
    private final ChatRepository chatRepository;
    private final ChatService chatService;
    private final UserRepository userRepository;
    private final MessageMapper messageMapper;

    public MongoMessageSearchService(
            MongoTemplate mongoTemplate,
            ChatRepository chatRepository,
            ChatService chatService,
            UserRepository userRepository,
            MessageMapper messageMapper
    ) {
        this.mongoTemplate = mongoTemplate;
        this.chatRepository = chatRepository;
        this.chatService = chatService;
        this.userRepository = userRepository;
        this.messageMapper = messageMapper;
    }

    @Override
    public List<MessageDto> search(String viewerUserId, String query, String chatId, int limit) {
        if (query == null || query.isBlank()) {
            return List.of();
        }

        List<String> allowedChatIds;
        if (chatId != null && !chatId.isBlank()) {
            chatService.requireMembership(chatId, viewerUserId);
            allowedChatIds = List.of(chatId);
        } else {
            allowedChatIds = chatRepository.findAllByMemberUserIdOrderByUpdatedAtDesc(viewerUserId)
                    .stream()
                    .map(Chat::getId)
                    .toList();
        }

        if (allowedChatIds.isEmpty()) {
            return List.of();
        }

        int boundedLimit = Math.min(Math.max(limit, 1), 50);
        TextCriteria textCriteria = TextCriteria.forDefaultLanguage().matchingAny(query.trim().split("\\s+"));
        Query textQuery = TextQuery.queryText(textCriteria)
                .sortByScore()
                .addCriteria(Criteria.where("chatId").in(allowedChatIds)
                        .and("deletedForEveryone").ne(true)
                        .and("deletedFor").ne(viewerUserId));
        textQuery.with(PageRequest.of(0, boundedLimit));

        List<Message> results = mongoTemplate.find(textQuery, Message.class);
        if (results.isEmpty()) {
            return List.of();
        }

        Set<String> senderIds = results.stream().map(Message::getSenderId).collect(Collectors.toSet());
        Map<String, User> userMap = userRepository.findAllById(senderIds).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));

        return results.stream()
                .map(m -> messageMapper.toDto(m, userMap))
                .toList();
    }
}
