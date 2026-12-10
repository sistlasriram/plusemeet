package com.pulsemeet.dto.media;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record PresignUploadRequest(
        @NotBlank(message = "File name is required")
        @Size(max = 255, message = "File name is too long")
        String fileName,

        @NotBlank(message = "Content type is required")
        @Size(max = 120, message = "Content type is too long")
        String contentType,

        @Min(value = 1, message = "File size must be positive")
        @Max(value = 26214400, message = "File size exceeds 25 MB limit")
        long sizeBytes
) {}
