package com.pulsemeet.dto.chat;

import java.util.Set;

public record ReactionDto(
        String emoji,
        Set<String> userIds
) {}
