package com.pulsemeet.controller;

import com.pulsemeet.dto.media.AttachmentDto;
import com.pulsemeet.dto.media.PresignUploadRequest;
import com.pulsemeet.dto.media.PresignUploadResponse;
import com.pulsemeet.security.UserPrincipal;
import com.pulsemeet.service.MediaStorageService;
import com.pulsemeet.service.RateLimitService;
import jakarta.validation.Valid;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;

@RestController
@RequestMapping("/api/media")
public class MediaController {

    private final MediaStorageService mediaStorageService;
    private final RateLimitService rateLimitService;

    public MediaController(MediaStorageService mediaStorageService, RateLimitService rateLimitService) {
        this.mediaStorageService = mediaStorageService;
        this.rateLimitService = rateLimitService;
    }

    @PostMapping("/presign")
    public ResponseEntity<PresignUploadResponse> presign(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody PresignUploadRequest request
    ) {
        rateLimitService.checkLimit("upload", principal.getId(), 15, 60);
        return ResponseEntity.ok(mediaStorageService.createPresignedUpload(principal.getId(), request));
    }

    @PutMapping("/upload/{fileId}")
    public ResponseEntity<AttachmentDto> uploadPresigned(
            @PathVariable String fileId,
            @RequestParam("uid") String userId,
            @RequestParam("exp") long exp,
            @RequestParam("sig") String sig,
            @RequestParam(value = "name", defaultValue = "file.bin") String fileName,
            @RequestParam(value = "duration", required = false) Integer durationSeconds,
            @RequestBody byte[] body
    ) {
        AttachmentDto dto = mediaStorageService.storePresignedUpload(
                fileId, userId, exp, sig, fileName, body, durationSeconds);
        return ResponseEntity.ok(dto);
    }

    @GetMapping("/files/{fileId}")
    public ResponseEntity<Resource> getFile(
            @PathVariable String fileId,
            @RequestParam("exp") long exp,
            @RequestParam("sig") String sig,
            @RequestParam(value = "name", defaultValue = "file.bin") String fileName
    ) {
        MediaStorageService.LoadedFile loaded = mediaStorageService.loadSignedFile(fileId, exp, sig, fileName);
        ContentDisposition disposition = (loaded.inlineSafe()
                ? ContentDisposition.inline()
                : ContentDisposition.attachment())
                .filename(loaded.fileName(), StandardCharsets.UTF_8)
                .build();

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .header("X-Content-Type-Options", "nosniff")
                .header(HttpHeaders.ACCEPT_RANGES, "bytes")
                .header(HttpHeaders.CACHE_CONTROL, "private, max-age=300")
                .contentType(MediaType.parseMediaType(loaded.mimeType()))
                .body(loaded.resource());
    }
}
