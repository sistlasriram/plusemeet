package com.pulsemeet.repository;

import com.pulsemeet.model.Chat;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;

import java.util.List;
import java.util.Optional;

public interface ChatRepository extends MongoRepository<Chat, String> {

    Optional<Chat> findByDirectKey(String directKey);

    @Query(value = "{ 'members.userId': ?0 }", sort = "{ 'updatedAt': -1 }")
    List<Chat> findAllByMemberUserIdOrderByUpdatedAtDesc(String userId);

    @Query(value = "{ '_id': ?0, 'members.userId': ?1 }", exists = true)
    boolean existsByIdAndMemberUserId(String chatId, String userId);
}
