package com.pulsemeet.repository;

import com.pulsemeet.model.Poll;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface PollRepository extends MongoRepository<Poll, String> {

    List<Poll> findByChatIdOrderByCreatedAtDesc(String chatId);
}
