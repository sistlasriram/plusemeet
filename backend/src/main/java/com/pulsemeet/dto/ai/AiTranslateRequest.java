package com.pulsemeet.dto.ai;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AiTranslateRequest(
        @NotBlank(message = "Text is required")
        @Size(max = 4000, message = "Text is too long")
        String text,

        @NotBlank(message = "Target language is required")
        @Size(max = 40, message = "Language name is too long")
        String targetLanguage
) {}
