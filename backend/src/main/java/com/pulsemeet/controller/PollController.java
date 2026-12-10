package com.pulsemeet.controller;

import com.pulsemeet.dto.chat.CreatePollRequest;
import com.pulsemeet.dto.chat.PollDto;
import com.pulsemeet.dto.chat.PollVoteRequest;
import com.pulsemeet.security.UserPrincipal;
import com.pulsemeet.service.PollService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
public class PollController {

    private final PollService pollService;

    public PollController(PollService pollService) {
        this.pollService = pollService;
    }

    @PostMapping("/api/chats/{chatId}/polls")
    public ResponseEntity<PollDto> createPoll(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable String chatId,
            @Valid @RequestBody CreatePollRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(pollService.createPoll(chatId, principal.getId(), request));
    }

    @GetMapping("/api/chats/{chatId}/polls")
    public ResponseEntity<List<PollDto>> listPolls(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable String chatId
    ) {
        return ResponseEntity.ok(pollService.getChatPolls(chatId, principal.getId()));
    }

    @PostMapping("/api/polls/{pollId}/vote")
    public ResponseEntity<PollDto> vote(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable String pollId,
            @Valid @RequestBody PollVoteRequest request
    ) {
        return ResponseEntity.ok(pollService.vote(pollId, principal.getId(), request.optionId()));
    }
}
