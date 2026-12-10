package com.pulsemeet.dto.ai;

import java.util.List;

public record AiResponses(
        String result,
        List<String> suggestions,
        boolean cached,
        long remainingQuota
) {}
