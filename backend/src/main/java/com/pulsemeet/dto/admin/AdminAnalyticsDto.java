package com.pulsemeet.dto.admin;

import java.util.List;

public record AdminAnalyticsDto(
        long totalUsers,
        long totalMessages,
        long totalMeetings,
        long dailyActiveUsers,
        long totalCallMinutes,
        List<DailyCountDto> messagesPerDay,
        List<TopGroupDto> topGroups
) {
    public record DailyCountDto(String date, long count) {}
    public record TopGroupDto(String chatId, String name, long messageCount) {}
}
