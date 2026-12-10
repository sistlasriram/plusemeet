package com.pulsemeet.service;

import com.pulsemeet.dto.chat.CreatePollRequest;
import com.pulsemeet.dto.chat.MessageDto;
import com.pulsemeet.dto.chat.PollDto;
import com.pulsemeet.exception.BadRequestException;
import com.pulsemeet.exception.ResourceNotFoundException;
import com.pulsemeet.mapper.MessageMapper;
import com.pulsemeet.model.*;
import com.pulsemeet.repository.ChatRepository;
import com.pulsemeet.repository.MessageRepository;
import com.pulsemeet.repository.PollRepository;
import com.pulsemeet.security.InputSanitizer;
import com.pulsemeet.websocket.RedisChatEvent;
import com.pulsemeet.websocket.RedisMessageRelay;
import com.pulsemeet.websocket.WsEvent;
import com.pulsemeet.websocket.WsEventType;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.*;

@Service
public class PollService {

    private final PollRepository pollRepository;
    private final ChatRepository chatRepository;
    private final MessageRepository messageRepository;
    private final ChatService chatService;
    private final UserService userService;
    private final MessageMapper messageMapper;
    private final InputSanitizer inputSanitizer;
    private final UnreadCounterService unreadCounterService;
    private final RedisMessageRelay redisMessageRelay;

    public PollService(
            PollRepository pollRepository,
            ChatRepository chatRepository,
            MessageRepository messageRepository,
            ChatService chatService,
            UserService userService,
            MessageMapper messageMapper,
            InputSanitizer inputSanitizer,
            UnreadCounterService unreadCounterService,
            RedisMessageRelay redisMessageRelay
    ) {
        this.pollRepository = pollRepository;
        this.chatRepository = chatRepository;
        this.messageRepository = messageRepository;
        this.chatService = chatService;
        this.userService = userService;
        this.messageMapper = messageMapper;
        this.inputSanitizer = inputSanitizer;
        this.unreadCounterService = unreadCounterService;
        this.redisMessageRelay = redisMessageRelay;
    }

    public PollDto createPoll(String chatId, String creatorId, CreatePollRequest request) {
        Chat chat = chatService.requireMembership(chatId, creatorId);
        User creator = userService.getUserEntityById(creatorId);

        String cleanQuestion = inputSanitizer.sanitizePlainText(request.question());
        if (cleanQuestion == null || cleanQuestion.length() < 2) {
            throw new BadRequestException("INVALID_QUESTION", "Poll question must be at least 2 characters");
        }

        List<Poll.PollOption> options = new ArrayList<>();
        for (int i = 0; i < request.options().size(); i++) {
            String optText = inputSanitizer.sanitizePlainText(request.options().get(i));
            if (optText != null && !optText.isBlank()) {
                options.add(new Poll.PollOption("opt_" + (i + 1), optText));
            }
        }
        if (options.size() < 2) {
            throw new BadRequestException("TOO_FEW_OPTIONS", "Poll requires at least 2 valid options");
        }

        Poll poll = new Poll();
        poll.setChatId(chatId);
        poll.setCreatedBy(creatorId);
        poll.setQuestion(cleanQuestion);
        poll.setAllowMultiple(request.allowMultiple());
        poll.setOptions(options);
        poll = pollRepository.save(poll);

        Message msg = new Message();
        msg.setChatId(chatId);
        msg.setSenderId(creatorId);
        msg.setType(MessageType.POLL);
        msg.setContent(cleanQuestion);
        msg.setPollId(poll.getId());
        msg.setDeliveredTo(new HashSet<>(Set.of(creatorId)));
        msg.setSeenBy(new HashSet<>(Set.of(creatorId)));
        msg.setCreatedAt(Instant.now());
        msg = messageRepository.save(msg);

        chat.setLastMessageSnapshot(new Chat.LastMessageSnapshot(
                msg.getId(), creatorId, creator.getName(), MessageType.POLL,
                "Poll: " + cleanQuestion, msg.getCreatedAt()));
        chat.setUpdatedAt(msg.getCreatedAt());
        chatRepository.save(chat);

        List<String> recipients = chat.getMembers().stream().map(Chat.ChatMember::getUserId).toList();
        for (String uid : recipients) {
            if (!uid.equals(creatorId)) {
                unreadCounterService.increment(uid, chatId);
            }
        }

        MessageDto msgDto = messageMapper.toDto(msg, creator);
        redisMessageRelay.publish(new RedisChatEvent(
                msgDto, WsEvent.of(WsEventType.MESSAGE_CREATED, chatId, msgDto), recipients));

        return toDto(poll);
    }

    public PollDto vote(String pollId, String userId, String optionId) {
        Poll poll = pollRepository.findById(pollId)
                .orElseThrow(() -> new ResourceNotFoundException("POLL_NOT_FOUND", "Poll not found"));
        Chat chat = chatService.requireMembership(poll.getChatId(), userId);
        if (poll.isClosed()) {
            throw new BadRequestException("POLL_CLOSED", "This poll is closed");
        }

        Poll.PollOption target = poll.getOptions().stream()
                .filter(o -> o.getId().equals(optionId))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("OPTION_NOT_FOUND", "Poll option not found"));

        boolean alreadyVotedThis = target.getVoterIds().contains(userId);
        if (!poll.isAllowMultiple()) {
            poll.getOptions().forEach(o -> o.getVoterIds().remove(userId));
        }

        if (alreadyVotedThis) {
            target.getVoterIds().remove(userId);
        } else {
            target.getVoterIds().add(userId);
        }

        poll = pollRepository.save(poll);
        PollDto dto = toDto(poll);
        List<String> recipients = chat.getMembers().stream().map(Chat.ChatMember::getUserId).toList();
        redisMessageRelay.publishEvent(new RedisChatEvent(
                WsEvent.of(WsEventType.POLL_UPDATED, chat.getId(), dto), recipients));
        return dto;
    }

    public List<PollDto> getChatPolls(String chatId, String userId) {
        chatService.requireMembership(chatId, userId);
        return pollRepository.findByChatIdOrderByCreatedAtDesc(chatId).stream()
                .map(this::toDto)
                .toList();
    }

    private PollDto toDto(Poll p) {
        List<PollDto.PollOptionDto> optDtos = p.getOptions().stream()
                .map(o -> new PollDto.PollOptionDto(o.getId(), o.getText(), o.getVoterIds()))
                .toList();
        return new PollDto(p.getId(), p.getChatId(), p.getCreatedBy(), p.getQuestion(),
                p.isAllowMultiple(), p.isClosed(), optDtos, p.getCreatedAt());
    }
}
