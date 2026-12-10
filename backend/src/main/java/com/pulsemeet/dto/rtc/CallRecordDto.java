package com.pulsemeet.dto.rtc;

import com.pulsemeet.dto.user.UserSummaryDto;
import com.pulsemeet.model.CallStatus;
import com.pulsemeet.model.CallType;

import java.time.Instant;

public record CallRecordDto(
        String id,
        String callerId,
        String calleeId,
        UserSummaryDto peer,
        String chatId,
        CallType callType,
        CallStatus status,
        Instant startedAt,
        Instant answeredAt,
        Instant endedAt,
        long durationSeconds
) {}
