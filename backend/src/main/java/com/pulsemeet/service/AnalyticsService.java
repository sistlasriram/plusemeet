package com.pulsemeet.service;

import com.pulsemeet.dto.admin.AdminAnalyticsDto;
import com.pulsemeet.model.Chat;
import com.pulsemeet.model.ChatType;
import com.pulsemeet.repository.CallRecordRepository;
import com.pulsemeet.repository.ChatRepository;
import com.pulsemeet.repository.MeetingRepository;
import com.pulsemeet.repository.MessageRepository;
import com.pulsemeet.repository.UserRepository;
import org.bson.Document;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.*;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class AnalyticsService {

    private final MongoTemplate mongoTemplate;
    private final UserRepository userRepository;
    private final MessageRepository messageRepository;
    private final MeetingRepository meetingRepository;
    private final ChatRepository chatRepository;
    private final CallRecordRepository callRecordRepository;

    public AnalyticsService(
            MongoTemplate mongoTemplate,
            UserRepository userRepository,
            MessageRepository messageRepository,
            MeetingRepository meetingRepository,
            ChatRepository chatRepository,
            CallRecordRepository callRecordRepository
    ) {
        this.mongoTemplate = mongoTemplate;
        this.userRepository = userRepository;
        this.messageRepository = messageRepository;
        this.meetingRepository = meetingRepository;
        this.chatRepository = chatRepository;
        this.callRecordRepository = callRecordRepository;
    }

    public AdminAnalyticsDto getAnalytics() {
        long totalUsers = userRepository.count();
        long totalMessages = messageRepository.count();
        long totalMeetings = meetingRepository.count();

        Instant last24h = Instant.now().minus(1, ChronoUnit.DAYS);
        Aggregation dauAgg = Aggregation.newAggregation(
                Aggregation.match(Criteria.where("createdAt").gte(last24h)),
                Aggregation.group("senderId"),
                Aggregation.count().as("dau")
        );
        Document dauDoc = mongoTemplate.aggregate(dauAgg, "messages", Document.class).getUniqueMappedResult();
        long dau = dauDoc != null ? ((Number) dauDoc.get("dau")).longValue() : 0L;

        Aggregation callAgg = Aggregation.newAggregation(
                Aggregation.group().sum("durationSeconds").as("totalSeconds")
        );
        Document callDoc = mongoTemplate.aggregate(callAgg, "call_records", Document.class).getUniqueMappedResult();
        long totalCallSeconds = callDoc != null && callDoc.get("totalSeconds") != null
                ? ((Number) callDoc.get("totalSeconds")).longValue()
                : 0L;
        long totalCallMinutes = totalCallSeconds / 60;

        Instant last14d = Instant.now().minus(14, ChronoUnit.DAYS);
        Aggregation dailyAgg = Aggregation.newAggregation(
                Aggregation.match(Criteria.where("createdAt").gte(last14d)),
                Aggregation.project()
                        .and(DateOperators.DateToString.dateOf("createdAt").toString("%Y-%m-%d")).as("date"),
                Aggregation.group("date").count().as("count"),
                Aggregation.sort(Sort.Direction.ASC, "_id")
        );
        List<Document> dailyDocs = mongoTemplate.aggregate(dailyAgg, "messages", Document.class).getMappedResults();
        List<AdminAnalyticsDto.DailyCountDto> messagesPerDay = dailyDocs.stream()
                .map(d -> new AdminAnalyticsDto.DailyCountDto(
                        String.valueOf(d.get("_id")),
                        ((Number) d.get("count")).longValue()))
                .toList();

        Aggregation topGroupsAgg = Aggregation.newAggregation(
                Aggregation.group("chatId").count().as("messageCount"),
                Aggregation.sort(Sort.Direction.DESC, "messageCount"),
                Aggregation.limit(10)
        );
        List<Document> topChatDocs = mongoTemplate.aggregate(topGroupsAgg, "messages", Document.class).getMappedResults();
        List<String> chatIds = topChatDocs.stream().map(d -> String.valueOf(d.get("_id"))).toList();
        Map<String, Chat> chatMap = chatRepository.findAllById(chatIds).stream()
                .filter(c -> c.getType() == ChatType.GROUP)
                .collect(Collectors.toMap(Chat::getId, Function.identity()));

        List<AdminAnalyticsDto.TopGroupDto> topGroups = new ArrayList<>();
        for (Document doc : topChatDocs) {
            String cid = String.valueOf(doc.get("_id"));
            Chat group = chatMap.get(cid);
            if (group != null) {
                topGroups.add(new AdminAnalyticsDto.TopGroupDto(
                        cid,
                        group.getName(),
                        ((Number) doc.get("messageCount")).longValue()
                ));
            }
            if (topGroups.size() >= 5) break;
        }

        return new AdminAnalyticsDto(
                totalUsers,
                totalMessages,
                totalMeetings,
                dau,
                totalCallMinutes,
                messagesPerDay,
                topGroups
        );
    }
}
