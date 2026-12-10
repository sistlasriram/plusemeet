package com.pulsemeet.controller;

import com.pulsemeet.dto.ai.*;
import com.pulsemeet.security.UserPrincipal;
import com.pulsemeet.service.AiService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/ai")
public class AiController {

    private final AiService aiService;

    public AiController(AiService aiService) {
        this.aiService = aiService;
    }

    @PostMapping("/summarize")
    public ResponseEntity<AiResponses> summarize(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody AiSummarizeRequest request
    ) {
        return ResponseEntity.ok(aiService.summarizeChat(
                principal.getId(), request.chatId(), request.messageLimit() > 0 ? request.messageLimit() : 25));
    }

    @PostMapping("/smart-replies")
    public ResponseEntity<AiResponses> smartReplies(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody AiSmartReplyRequest request
    ) {
        return ResponseEntity.ok(aiService.suggestSmartReplies(principal.getId(), request.chatId()));
    }

    @PostMapping("/translate")
    public ResponseEntity<AiResponses> translate(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody AiTranslateRequest request
    ) {
        return ResponseEntity.ok(aiService.translateMessage(
                principal.getId(), request.text(), request.targetLanguage()));
    }

    @PostMapping("/meeting-notes")
    public ResponseEntity<AiResponses> meetingNotes(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody AiMeetingNotesRequest request
    ) {
        return ResponseEntity.ok(aiService.generateMeetingNotes(
                principal.getId(), request.meetingCode(), request.transcript()));
    }
}
