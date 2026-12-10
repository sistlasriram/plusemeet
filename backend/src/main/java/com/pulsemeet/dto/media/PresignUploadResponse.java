package com.pulsemeet.dto.media;

import java.time.Instant;
import java.util.Map;

public record PresignUploadResponse(
        String fileId,
        String provider,
        String uploadUrl,
        String method,
        String fileUrl,
        Map<String, String> formFields,
        Instant expiresAt
) {}
