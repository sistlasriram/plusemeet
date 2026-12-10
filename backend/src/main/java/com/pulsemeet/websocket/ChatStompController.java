package com.pulsemeet.websocket;

import com.pulsemeet.dto.chat.PresenceHeartbeatPayload;
import com.pulsemeet.dto.chat.ReceiptPayload;
import com.pulsemeet.dto.chat.SendMessageRequest;
import com.pulsemeet.dto.chat.TypingPayload;
import com.pulsemeet.dto.rtc.CallSignalPayload;
import com.pulsemeet.dto.rtc.MeetingChatPayload;
import com.pulsemeet.dto.rtc.MeetingSignalPayload;
import com.pulsemeet.exception.ApiError;
import com.pulsemeet.exception.ApiException;
import com.pulsemeet.model.PresenceStatus;
import com.pulsemeet.security.UserPrincipal;
import com.pulsemeet.service.*;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.messaging.handler.annotation.MessageExceptionHandler;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.simp.annotation.SendToUser;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;

import java.util.Map;

@Controller
public class ChatStompController {

    private final MessageService messageService;
    private final TypingService typingService;
    private final PresenceService presenceService;
    private final CallService callService;
    private final MeetingService meetingService;

    public ChatStompController(
            MessageService messageService,
            TypingService typingService,
            PresenceService presenceService,
            CallService callService,
            MeetingService meetingService
    ) {
        this.messageService = messageService;
        this.typingService = typingService;
        this.presenceService = presenceService;
        this.callService = callService;
        this.meetingService = meetingService;
    }

    @MessageMapping("/chat.send")
    public void sendMessage(@Valid @Payload SendMessageRequest request, Authentication authentication) {
        UserPrincipal principal = (UserPrincipal) authentication.getPrincipal();
        messageService.sendMessage(principal.getId(), request);
    }

    @MessageMapping("/chat.typing")
    public void typing(@Valid @Payload TypingPayload payload, Authentication authentication) {
        UserPrincipal principal = (UserPrincipal) authentication.getPrincipal();
        typingService.updateTyping(payload.chatId(), principal.getId(), payload.typing());
    }

    @MessageMapping("/chat.delivered")
    public void delivered(@Valid @Payload ReceiptPayload payload, Authentication authentication) {
        UserPrincipal principal = (UserPrincipal) authentication.getPrincipal();
        messageService.markDelivered(payload.chatId(), payload.messageId(), principal.getId());
    }

    @MessageMapping("/chat.seen")
    public void seen(@Valid @Payload ReceiptPayload payload, Authentication authentication) {
        UserPrincipal principal = (UserPrincipal) authentication.getPrincipal();
        messageService.markSeen(payload.chatId(), payload.messageId(), principal.getId());
    }

    @MessageMapping("/presence.heartbeat")
    public void heartbeat(@Payload(required = false) PresenceHeartbeatPayload payload, Authentication authentication) {
        UserPrincipal principal = (UserPrincipal) authentication.getPrincipal();
        PresenceStatus status = payload != null && payload.status() != null
                ? payload.status()
                : PresenceStatus.ONLINE;
        presenceService.updatePresence(principal.getId(), status);
    }

    @MessageMapping("/call.signal")
    public void callSignal(@Valid @Payload CallSignalPayload payload, Authentication authentication) {
        UserPrincipal principal = (UserPrincipal) authentication.getPrincipal();
        callService.handleSignal(principal.getId(), payload);
    }

    @MessageMapping("/meeting.signal")
    public void meetingSignal(@Valid @Payload MeetingSignalPayload payload, Authentication authentication) {
        UserPrincipal principal = (UserPrincipal) authentication.getPrincipal();
        meetingService.relaySignal(principal.getId(), payload);
    }

    @MessageMapping("/meeting.hand")
    public void meetingHand(@Payload Map<String, Object> payload, Authentication authentication) {
        UserPrincipal principal = (UserPrincipal) authentication.getPrincipal();
        String code = String.valueOf(payload.getOrDefault("meetingCode", ""));
        boolean raised = Boolean.parseBoolean(String.valueOf(payload.getOrDefault("raised", false)));
        if (!code.isBlank()) {
            meetingService.toggleHandRaise(code, principal.getId(), raised);
        }
    }

    @MessageMapping("/meeting.reaction")
    public void meetingReaction(@Payload Map<String, Object> payload, Authentication authentication) {
        UserPrincipal principal = (UserPrincipal) authentication.getPrincipal();
        String code = String.valueOf(payload.getOrDefault("meetingCode", ""));
        String emoji = String.valueOf(payload.getOrDefault("emoji", ""));
        if (!code.isBlank() && !emoji.isBlank()) {
            meetingService.sendReaction(code, principal.getId(), emoji);
        }
    }

    @MessageMapping("/meeting.chat")
    public void meetingChat(@Valid @Payload MeetingChatPayload payload, Authentication authentication) {
        UserPrincipal principal = (UserPrincipal) authentication.getPrincipal();
        meetingService.sendMeetingChat(payload.meetingCode(), principal.getId(), payload.content());
    }

    @MessageMapping("/meeting.whiteboard")
    public void meetingWhiteboard(@Payload Map<String, Object> payload, Authentication authentication) {
        UserPrincipal principal = (UserPrincipal) authentication.getPrincipal();
        String code = String.valueOf(payload.getOrDefault("meetingCode", ""));
        if (!code.isBlank()) {
            meetingService.relayWhiteboardEvent(code, principal.getId(), payload);
        }
    }

    @MessageExceptionHandler(ApiException.class)
    @SendToUser("/queue/errors")
    public ApiError handleApiException(ApiException ex) {
        return ApiError.of(
                ex.getStatus().value(),
                ex.getStatus().getReasonPhrase(),
                ex.getCode(),
                ex.getMessage(),
                "/ws"
        );
    }

    @MessageExceptionHandler(Exception.class)
    @SendToUser("/queue/errors")
    public ApiError handleGenericException(Exception ex) {
        return ApiError.of(
                HttpStatus.BAD_REQUEST.value(),
                HttpStatus.BAD_REQUEST.getReasonPhrase(),
                "STOMP_ERROR",
                "Failed to process WebSocket frame",
                "/ws"
        );
    }
}
