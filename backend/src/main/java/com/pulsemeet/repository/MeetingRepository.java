package com.pulsemeet.repository;

import com.pulsemeet.model.Meeting;
import com.pulsemeet.model.MeetingStatus;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface MeetingRepository extends MongoRepository<Meeting, String> {

    Optional<Meeting> findByCode(String code);

    @Query(value = "{ $or: [ { 'hostId': ?0 }, { 'participants.userId': ?0 }, { 'invitedEmails': ?1 } ] }",
           sort = "{ 'createdAt': -1 }")
    List<Meeting> findRelevantMeetings(String userId, String userEmail);

    List<Meeting> findByStatusAndReminderSentFalseAndScheduledAtBetween(
            MeetingStatus status, Instant start, Instant end);
}
