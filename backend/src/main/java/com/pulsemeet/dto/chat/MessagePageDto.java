package com.pulsemeet.dto.chat;

import java.util.List;

public record MessagePageDto(
        List<MessageDto> items,
        String nextCursor,
        boolean hasMore
) {}
