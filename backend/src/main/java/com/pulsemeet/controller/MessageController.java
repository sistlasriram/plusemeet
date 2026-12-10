package com.pulsemeet.controller;

import com.pulsemeet.dto.chat.MessageDto;
import com.pulsemeet.dto.chat.MessagePageDto;
import com.pulsemeet.security.UserPrincipal;
import com.pulsemeet.service.MessageService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/chats/{chatId}/messages")
public class MessageController {

    private final MessageService messageService;

    public MessageController(MessageService messageService) {
        this.messageService = messageService;
    }

    @GetMapping
    public ResponseEntity<MessagePageDto> getMessages(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable String chatId,
            @RequestParam(value = "cursor", required = false) String cursor,
            @RequestParam(value = "limit", defaultValue = "30") Integer limit
    ) {
        return ResponseEntity.ok(messageService.getChatMessages(chatId, principal.getId(), cursor, limit));
    }

    @GetMapping("/sync")
    public ResponseEntity<List<MessageDto>> syncMessages(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable String chatId,
            @RequestParam(value = "afterMessageId", required = false) String afterMessageId,
            @RequestParam(value = "limit", defaultValue = "100") int limit
    ) {
        return ResponseEntity.ok(messageService.syncMissedMessages(chatId, principal.getId(), afterMessageId, limit));
    }
}
