package com.pulsemeet.dto.chat;

import java.time.Instant;
import java.util.List;
import java.util.Set;

public record PollDto(
        String id,
        String chatId,
        String createdBy,
        String question,
        boolean allowMultiple,
        boolean closed,
        List<PollOptionDto> options,
        Instant createdAt
) {
    public record PollOptionDto(
            String id,
            String text,
            Set<String> voterIds
    ) {}
}
