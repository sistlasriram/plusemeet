package com.pulsemeet.service;

import com.pulsemeet.dto.chat.CreatePollRequest;
import com.pulsemeet.dto.chat.PollDto;
import com.pulsemeet.exception.BadRequestException;
import com.pulsemeet.mapper.MessageMapper;
import com.pulsemeet.model.*;
import com.pulsemeet.repository.ChatRepository;
import com.pulsemeet.repository.MessageRepository;
import com.pulsemeet.repository.PollRepository;
import com.pulsemeet.security.InputSanitizer;
import com.pulsemeet.websocket.RedisChatEvent;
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
class PollServiceTest {

    @Mock private PollRepository pollRepository;
    @Mock private ChatRepository chatRepository;
    @Mock private MessageRepository messageRepository;
    @Mock private ChatService chatService;
    @Mock private UserService userService;
    @Mock private UnreadCounterService unreadCounterService;
    @Mock private RedisMessageRelay redisMessageRelay;

    private PollService pollService;

    @BeforeEach
    void setUp() {
        pollService = new PollService(
                pollRepository,
                chatRepository,
                messageRepository,
                chatService,
                userService,
                new MessageMapper(),
                new InputSanitizer(),
                unreadCounterService,
                redisMessageRelay
        );
    }

    @Test
    void createPoll_persistsPollAndSystemMessageAndPublishes() {
        Chat chat = new Chat();
        chat.setId("c1");
        chat.setMembers(List.of(
                new Chat.ChatMember("u1", ChatRole.ADMIN, Instant.now()),
                new Chat.ChatMember("u2", ChatRole.MEMBER, Instant.now())
        ));
        User creator = new User();
        creator.setId("u1");
        creator.setName("Alice");

        when(chatService.requireMembership("c1", "u1")).thenReturn(chat);
        when(userService.getUserEntityById("u1")).thenReturn(creator);
        when(pollRepository.save(any(Poll.class))).thenAnswer(inv -> {
            Poll p = inv.getArgument(0);
            p.setId("poll-1");
            return p;
        });
        when(messageRepository.save(any(Message.class))).thenAnswer(inv -> {
            Message m = inv.getArgument(0);
            m.setId("msg-poll-1");
            return m;
        });

        PollDto dto = pollService.createPoll("c1", "u1",
                new CreatePollRequest("Lunch spot?", List.of("Tacos", "Sushi"), false));

        assertThat(dto.id()).isEqualTo("poll-1");
        assertThat(dto.question()).isEqualTo("Lunch spot?");
        assertThat(dto.options()).hasSize(2);
        verify(unreadCounterService).increment("u2", "c1");
        verify(unreadCounterService, never()).increment("u1", "c1");
        verify(redisMessageRelay).publish(any(RedisChatEvent.class));
    }

    @Test
    void vote_switchesSingleChoiceVoteAndTogglesOffOnRepeatClick() {
        Chat chat = new Chat();
        chat.setId("c1");
        chat.setMembers(List.of(new Chat.ChatMember("u1", ChatRole.MEMBER, Instant.now())));

        Poll poll = new Poll();
        poll.setId("poll-1");
        poll.setChatId("c1");
        poll.setAllowMultiple(false);
        Poll.PollOption opt1 = new Poll.PollOption("opt_1", "Tacos");
        Poll.PollOption opt2 = new Poll.PollOption("opt_2", "Sushi");
        poll.setOptions(List.of(opt1, opt2));

        when(pollRepository.findById("poll-1")).thenReturn(Optional.of(poll));
        when(chatService.requireMembership("c1", "u1")).thenReturn(chat);
        when(pollRepository.save(any(Poll.class))).thenAnswer(inv -> inv.getArgument(0));

        PollDto first = pollService.vote("poll-1", "u1", "opt_1");
        assertThat(first.options().get(0).voterIds()).containsExactly("u1");

        PollDto switched = pollService.vote("poll-1", "u1", "opt_2");
        assertThat(switched.options().get(0).voterIds()).isEmpty();
        assertThat(switched.options().get(1).voterIds()).containsExactly("u1");

        PollDto toggledOff = pollService.vote("poll-1", "u1", "opt_2");
        assertThat(toggledOff.options().get(1).voterIds()).isEmpty();
    }

    @Test
    void createPoll_rejectsFewerThanTwoValidOptions() {
        Chat chat = new Chat();
        chat.setId("c1");
        User creator = new User();
        creator.setId("u1");

        when(chatService.requireMembership("c1", "u1")).thenReturn(chat);
        when(userService.getUserEntityById("u1")).thenReturn(creator);

        assertThatThrownBy(() -> pollService.createPoll("c1", "u1",
                new CreatePollRequest("Question?", List.of("OnlyOne", "   "), false)))
                .isInstanceOf(BadRequestException.class);
    }
}
