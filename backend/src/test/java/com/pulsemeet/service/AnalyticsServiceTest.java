package com.pulsemeet.service;

import com.pulsemeet.dto.admin.AdminAnalyticsDto;
import com.pulsemeet.model.Chat;
import com.pulsemeet.model.ChatType;
import com.pulsemeet.repository.*;
import org.bson.Document;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.aggregation.AggregationResults;

import java.util.List;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AnalyticsServiceTest {

    @Mock private MongoTemplate mongoTemplate;
    @Mock private UserRepository userRepository;
    @Mock private MessageRepository messageRepository;
    @Mock private MeetingRepository meetingRepository;
    @Mock private ChatRepository chatRepository;
    @Mock private CallRecordRepository callRecordRepository;

    private AnalyticsService analyticsService;

    @BeforeEach
    void setUp() {
        analyticsService = new AnalyticsService(
                mongoTemplate, userRepository, messageRepository, meetingRepository, chatRepository, callRecordRepository);
    }

    @Test
    void getAnalytics_aggregatesDauCallMinutesDailyCountsAndTopGroups() {
        when(userRepository.count()).thenReturn(25L);
        when(messageRepository.count()).thenReturn(320L);
        when(meetingRepository.count()).thenReturn(14L);

        AggregationResults<Document> dauRes = new AggregationResults<>(
                List.of(new Document("dau", 9L)), new Document());
        AggregationResults<Document> callRes = new AggregationResults<>(
                List.of(new Document("totalSeconds", 3600L)), new Document());
        AggregationResults<Document> dailyRes = new AggregationResults<>(
                List.of(new Document("_id", "2026-12-10").append("count", 42L)), new Document());
        AggregationResults<Document> topRes = new AggregationResults<>(
                List.of(new Document("_id", "g1").append("messageCount", 120L)), new Document());

        when(mongoTemplate.aggregate(any(Aggregation.class), eq("messages"), eq(Document.class)))
                .thenReturn(dauRes, dailyRes, topRes);
        when(mongoTemplate.aggregate(any(Aggregation.class), eq("call_records"), eq(Document.class)))
                .thenReturn(callRes);

        Chat group = new Chat();
        group.setId("g1");
        group.setType(ChatType.GROUP);
        group.setName("Engineering");
        when(chatRepository.findAllById(List.of("g1"))).thenReturn(List.of(group));

        AdminAnalyticsDto dto = analyticsService.getAnalytics();

        assertThat(dto.totalUsers()).isEqualTo(25L);
        assertThat(dto.totalMessages()).isEqualTo(320L);
        assertThat(dto.totalMeetings()).isEqualTo(14L);
        assertThat(dto.dailyActiveUsers()).isEqualTo(9L);
        assertThat(dto.totalCallMinutes()).isEqualTo(60L);
        assertThat(dto.messagesPerDay()).hasSize(1);
        assertThat(dto.topGroups()).singleElement().satisfies(g -> {
            assertThat(g.chatId()).isEqualTo("g1");
            assertThat(g.name()).isEqualTo("Engineering");
            assertThat(g.messageCount()).isEqualTo(120L);
        });
    }
}
