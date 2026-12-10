package com.pulsemeet.dto.media;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AttachmentDto(
        @NotBlank(message = "Attachment URL is required")
        @Size(max = 1000, message = "Attachment URL is too long")
        String url,

        @NotBlank(message = "File name is required")
        @Size(max = 255, message = "File name is too long")
        String fileName,

        @NotBlank(message = "MIME type is required")
        @Size(max = 120, message = "MIME type is too long")
        String mimeType,

        @Min(value = 0, message = "Size must be non-negative")
        long sizeBytes,

        Integer durationSeconds
) {}
