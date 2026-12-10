package com.pulsemeet.controller;

import com.pulsemeet.dto.auth.MessageResponse;
import com.pulsemeet.dto.chat.EditMessageRequest;
import com.pulsemeet.dto.chat.ForwardMessageRequest;
import com.pulsemeet.dto.chat.MessageDto;
import com.pulsemeet.dto.chat.ReactionRequest;
import com.pulsemeet.security.UserPrincipal;
import com.pulsemeet.service.MessageSearchService;
import com.pulsemeet.service.MessageService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/messages")
public class MessageActionsController {

    private final MessageService messageService;
    private final MessageSearchService messageSearchService;

    public MessageActionsController(
            MessageService messageService,
            MessageSearchService messageSearchService
    ) {
        this.messageService = messageService;
        this.messageSearchService = messageSearchService;
    }

    @GetMapping("/search")
    public ResponseEntity<List<MessageDto>> search(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam("q") String query,
            @RequestParam(value = "chatId", required = false) String chatId,
            @RequestParam(value = "limit", defaultValue = "20") int limit
    ) {
        return ResponseEntity.ok(messageSearchService.search(principal.getId(), query, chatId, limit));
    }

    @PatchMapping("/{messageId}")
    public ResponseEntity<MessageDto> edit(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable String messageId,
            @Valid @RequestBody EditMessageRequest request
    ) {
        return ResponseEntity.ok(messageService.editMessage(messageId, principal.getId(), request));
    }

    @DeleteMapping("/{messageId}/for-me")
    public ResponseEntity<MessageResponse> deleteForMe(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable String messageId
    ) {
        messageService.deleteForMe(messageId, principal.getId());
        return ResponseEntity.ok(new MessageResponse("Deleted for you"));
    }

    @DeleteMapping("/{messageId}/for-everyone")
    public ResponseEntity<MessageDto> deleteForEveryone(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable String messageId
    ) {
        return ResponseEntity.ok(messageService.deleteForEveryone(messageId, principal.getId()));
    }

    @PostMapping("/{messageId}/reactions")
    public ResponseEntity<MessageDto> toggleReaction(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable String messageId,
            @Valid @RequestBody ReactionRequest request
    ) {
        return ResponseEntity.ok(messageService.toggleReaction(messageId, principal.getId(), request.emoji()));
    }

    @PostMapping("/{messageId}/forward")
    public ResponseEntity<List<MessageDto>> forward(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable String messageId,
            @Valid @RequestBody ForwardMessageRequest request
    ) {
        return ResponseEntity.ok(messageService.forwardMessage(messageId, principal.getId(), request.targetChatIds()));
    }
}
