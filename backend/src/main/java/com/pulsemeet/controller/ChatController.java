package com.pulsemeet.controller;

import com.pulsemeet.dto.auth.MessageResponse;
import com.pulsemeet.dto.chat.*;
import com.pulsemeet.security.UserPrincipal;
import com.pulsemeet.service.ChatService;
import com.pulsemeet.service.MessageService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/chats")
public class ChatController {

    private final ChatService chatService;
    private final MessageService messageService;

    public ChatController(ChatService chatService, MessageService messageService) {
        this.chatService = chatService;
        this.messageService = messageService;
    }

    @PostMapping("/direct")
    public ResponseEntity<ChatDto> getOrCreateDirectChat(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody CreateDirectChatRequest request
    ) {
        return ResponseEntity.ok(chatService.getOrCreateDirectChat(principal.getId(), request.recipientId()));
    }

    @PostMapping("/group")
    public ResponseEntity<ChatDto> createGroupChat(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody CreateGroupChatRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(chatService.createGroupChat(principal.getId(), request));
    }

    @GetMapping
    public ResponseEntity<List<ChatDto>> listChats(@AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(chatService.getUserChats(principal.getId()));
    }

    @GetMapping("/{chatId}")
    public ResponseEntity<ChatDto> getChat(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable String chatId
    ) {
        return ResponseEntity.ok(chatService.getChatById(chatId, principal.getId()));
    }

    @PatchMapping("/{chatId}")
    public ResponseEntity<ChatDto> updateGroupChat(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable String chatId,
            @Valid @RequestBody UpdateGroupChatRequest request
    ) {
        return ResponseEntity.ok(chatService.updateGroupChat(chatId, principal.getId(), request));
    }

    @PostMapping("/{chatId}/members")
    public ResponseEntity<ChatDto> addMembers(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable String chatId,
            @Valid @RequestBody AddGroupMembersRequest request
    ) {
        return ResponseEntity.ok(chatService.addMembers(chatId, principal.getId(), request));
    }

    @DeleteMapping("/{chatId}/members/{userId}")
    public ResponseEntity<ChatDto> removeMember(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable String chatId,
            @PathVariable String userId
    ) {
        return ResponseEntity.ok(chatService.removeMember(chatId, principal.getId(), userId));
    }

    @PatchMapping("/{chatId}/members/{userId}/role")
    public ResponseEntity<ChatDto> updateMemberRole(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable String chatId,
            @PathVariable String userId,
            @Valid @RequestBody UpdateMemberRoleRequest request
    ) {
        return ResponseEntity.ok(chatService.updateMemberRole(chatId, principal.getId(), userId, request.role()));
    }

    @PostMapping("/{chatId}/leave")
    public ResponseEntity<MessageResponse> leaveGroup(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable String chatId
    ) {
        chatService.leaveGroup(chatId, principal.getId());
        return ResponseEntity.ok(new MessageResponse("Left group"));
    }

    @PatchMapping("/{chatId}/mute")
    public ResponseEntity<ChatDto> muteChat(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable String chatId,
            @RequestBody MuteChatRequest request
    ) {
        return ResponseEntity.ok(chatService.muteChat(chatId, principal.getId(), request.muted()));
    }

    @PostMapping("/{chatId}/read")
    public ResponseEntity<MessageResponse> markRead(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable String chatId,
            @Valid @RequestBody MarkReadRequest request
    ) {
        messageService.markSeen(chatId, request.lastReadMessageId(), principal.getId());
        return ResponseEntity.ok(new MessageResponse("Marked as read"));
    }

    @PostMapping("/{chatId}/pin/{messageId}")
    public ResponseEntity<ChatDto> pinMessage(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable String chatId,
            @PathVariable String messageId
    ) {
        return ResponseEntity.ok(chatService.pinMessage(chatId, principal.getId(), messageId));
    }

    @DeleteMapping("/{chatId}/pin/{messageId}")
    public ResponseEntity<ChatDto> unpinMessage(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable String chatId,
            @PathVariable String messageId
    ) {
        return ResponseEntity.ok(chatService.unpinMessage(chatId, principal.getId(), messageId));
    }

    @GetMapping("/{chatId}/media")
    public ResponseEntity<List<MessageDto>> getSharedMedia(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable String chatId,
            @RequestParam(value = "tab", defaultValue = "IMAGES") String tab,
            @RequestParam(value = "limit", defaultValue = "50") int limit
    ) {
        return ResponseEntity.ok(messageService.getSharedMedia(chatId, principal.getId(), tab, limit));
    }
}
