package com.pulsemeet.controller;

import com.pulsemeet.dto.user.E2eeBackupDto;
import com.pulsemeet.dto.user.E2eeBackupRequest;
import com.pulsemeet.dto.user.E2eeKeyRequest;
import com.pulsemeet.dto.user.PresenceDto;
import com.pulsemeet.dto.user.UpdateProfileRequest;
import com.pulsemeet.dto.user.UserSummaryDto;
import com.pulsemeet.security.UserPrincipal;
import com.pulsemeet.service.PresenceService;
import com.pulsemeet.service.UserService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/users")
public class UserController {

    private final UserService userService;
    private final PresenceService presenceService;

    public UserController(UserService userService, PresenceService presenceService) {
        this.userService = userService;
        this.presenceService = presenceService;
    }

    @GetMapping("/me")
    public ResponseEntity<UserSummaryDto> getCurrentUser(@AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(userService.getProfile(principal.getId()));
    }

    @PatchMapping("/me")
    public ResponseEntity<UserSummaryDto> updateProfile(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody UpdateProfileRequest request
    ) {
        return ResponseEntity.ok(userService.updateProfile(principal.getId(), request));
    }

    @GetMapping("/search")
    public ResponseEntity<List<UserSummaryDto>> searchUsers(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam("q") String query,
            @RequestParam(value = "limit", defaultValue = "15") int limit
    ) {
        return ResponseEntity.ok(userService.searchUsers(query, principal.getId(), limit));
    }

    @GetMapping("/presence")
    public ResponseEntity<Map<String, PresenceDto>> getPresences(@RequestParam("ids") List<String> ids) {
        return ResponseEntity.ok(presenceService.getPresences(ids));
    }

    @PostMapping("/{targetUserId}/block")
    public ResponseEntity<UserSummaryDto> blockUser(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable String targetUserId
    ) {
        return ResponseEntity.ok(userService.blockUser(principal.getId(), targetUserId));
    }

    @DeleteMapping("/{targetUserId}/block")
    public ResponseEntity<UserSummaryDto> unblockUser(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable String targetUserId
    ) {
        return ResponseEntity.ok(userService.unblockUser(principal.getId(), targetUserId));
    }

    @PutMapping("/me/e2ee-key")
    public ResponseEntity<UserSummaryDto> uploadE2eeKey(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody E2eeKeyRequest request
    ) {
        return ResponseEntity.ok(userService.updatePublicKey(principal.getId(), request.publicKeyJwk()));
    }

    @GetMapping("/{userId}/e2ee-key")
    public ResponseEntity<Map<String, String>> getUserE2eeKey(@PathVariable String userId) {
        String jwk = userService.getPublicKey(userId);
        return ResponseEntity.ok(jwk != null ? Map.of("publicKeyJwk", jwk) : Map.of());
    }

    @PutMapping("/me/e2ee-backup")
    public ResponseEntity<UserSummaryDto> saveE2eeKeyBackup(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody E2eeBackupRequest request
    ) {
        return ResponseEntity.ok(userService.saveE2eeKeyBackup(principal.getId(), request));
    }

    @GetMapping("/me/e2ee-backup")
    public ResponseEntity<E2eeBackupDto> getE2eeKeyBackup(@AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(userService.getE2eeKeyBackup(principal.getId()));
    }
}
