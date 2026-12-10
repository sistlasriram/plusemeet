package com.pulsemeet.dto.rtc;

import com.pulsemeet.model.CallType;
import jakarta.validation.constraints.NotBlank;

import java.util.Map;

public record CallSignalPayload(
        String callId,

        @NotBlank(message = "Target user ID is required")
        String targetUserId,

        String chatId,

        @NotBlank(message = "Signal type is required")
        String signalType,

        CallType callType,

        Map<String, Object> data
) {}
