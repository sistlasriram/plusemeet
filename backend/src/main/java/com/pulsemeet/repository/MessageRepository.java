package com.pulsemeet.repository;

import com.pulsemeet.model.Message;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface MessageRepository extends MongoRepository<Message, String> {

    @Query(value = "{ 'chatId': ?0, 'deletedFor': { $ne: ?1 } }", sort = "{ 'createdAt': -1, '_id': -1 }")
    List<Message> findLatestByChatId(String chatId, String viewerId, Pageable pageable);

    @Query(value = "{ 'chatId': ?0, 'deletedFor': { $ne: ?1 }, $or: [ { 'createdAt': { $lt: ?2 } }, { 'createdAt': ?2, '_id': { $lt: ?3 } } ] }",
           sort = "{ 'createdAt': -1, '_id': -1 }")
    List<Message> findOlderByChatIdCursor(String chatId, String viewerId, Instant cursorCreatedAt, String cursorId, Pageable pageable);

    @Query(value = "{ 'chatId': ?0, 'deletedFor': { $ne: ?1 }, $or: [ { 'createdAt': { $gt: ?2 } }, { 'createdAt': ?2, '_id': { $gt: ?3 } } ] }",
           sort = "{ 'createdAt': 1, '_id': 1 }")
    List<Message> findMissedAfterCursor(String chatId, String viewerId, Instant afterCreatedAt, String afterId, Pageable pageable);

    Optional<Message> findByChatIdAndSenderIdAndClientMessageId(String chatId, String senderId, String clientMessageId);
}
