package com.pulsemeet.service;

import com.pulsemeet.dto.chat.MessageDto;
import com.pulsemeet.mapper.MessageMapper;
import com.pulsemeet.model.Chat;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MongoMessageSearchServiceTest {

    @Mock private MongoTemplate mongoTemplate;
    @Mock private ChatRepository chatRepository;
    @Mock private ChatService chatService;
    @Mock private UserRepository userRepository;

    private MongoMessageSearchService searchService;

    @BeforeEach
    void setUp() {
        searchService = new MongoMessageSearchService(
                mongoTemplate, chatRepository, chatService, userRepository, new MessageMapper());
    }

    @Test
    void search_scopedToChatOrUserChats_returnsMatchingMessages() {
        assertThat(searchService.search("u1", "  ", null, 10)).isEmpty();

        Chat chat = new Chat();
        chat.setId("chat-1");
        when(chatService.requireMembership("chat-1", "u1")).thenReturn(chat);

        Message msg = new Message();
        msg.setId("m1");
        msg.setChatId("chat-1");
        msg.setSenderId("u2");
        msg.setContent("Deploy pipeline ready");
        msg.setCreatedAt(Instant.now());

        User u2 = new User();
        u2.setId("u2");
        u2.setName("Bob");

        when(mongoTemplate.find(any(Query.class), eq(Message.class))).thenReturn(List.of(msg));
        when(userRepository.findAllById(any())).thenReturn(List.of(u2));

        List<MessageDto> results = searchService.search("u1", "deploy", "chat-1", 10);
        assertThat(results).hasSize(1);
        assertThat(results.get(0).content()).isEqualTo("Deploy pipeline ready");
    }
}
