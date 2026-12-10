package com.pulsemeet.repository;

import com.pulsemeet.model.CallRecord;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;

import java.util.List;

public interface CallRecordRepository extends MongoRepository<CallRecord, String> {

    @Query(value = "{ $or: [ { 'callerId': ?0 }, { 'calleeId': ?0 } ] }", sort = "{ 'startedAt': -1 }")
    List<CallRecord> findByParticipantOrderByStartedAtDesc(String userId, Pageable pageable);
}
