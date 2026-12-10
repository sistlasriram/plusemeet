package com.pulsemeet.controller;

import com.pulsemeet.dto.auth.MessageResponse;
import com.pulsemeet.dto.notification.FcmTokenRequest;
import com.pulsemeet.security.UserPrincipal;
import com.pulsemeet.service.EmailDigestService;
import com.pulsemeet.service.PushNotificationService;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    private final PushNotificationService pushNotificationService;
    private final EmailDigestService emailDigestService;

    public NotificationController(
            PushNotificationService pushNotificationService,
            EmailDigestService emailDigestService
    ) {
        this.pushNotificationService = pushNotificationService;
        this.emailDigestService = emailDigestService;
    }

    @PostMapping("/fcm-token")
    public ResponseEntity<MessageResponse> registerFcmToken(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody FcmTokenRequest request
    ) {
        pushNotificationService.registerToken(principal.getId(), request.token());
        return ResponseEntity.ok(new MessageResponse("Push notification token registered"));
    }

    @DeleteMapping("/fcm-token")
    public ResponseEntity<MessageResponse> removeFcmToken(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody FcmTokenRequest request
    ) {
        pushNotificationService.removeToken(principal.getId(), request.token());
        return ResponseEntity.ok(new MessageResponse("Push notification token removed"));
    }

    @GetMapping(value = "/digest/unsubscribe", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> unsubscribeDigest(@RequestParam("token") String token) {
        boolean updated = emailDigestService.unsubscribeByToken(token);
        if (!updated) {
            return ResponseEntity.badRequest()
                    .body("<html><body><h2>Invalid or expired unsubscribe link.</h2></body></html>");
        }
        return ResponseEntity.ok(
                "<html><body><h2>You have been unsubscribed from PulseMeet email digests.</h2></body></html>");
    }
}
