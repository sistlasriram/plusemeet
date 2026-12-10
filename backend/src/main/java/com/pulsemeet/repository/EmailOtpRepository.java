package com.pulsemeet.repository;

import com.pulsemeet.model.EmailOtp;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Optional;

public interface EmailOtpRepository extends MongoRepository<EmailOtp, String> {

    Optional<EmailOtp> findTopByEmailIgnoreCaseAndConsumedFalseOrderByCreatedAtDesc(String email);

    void deleteByEmailIgnoreCase(String email);
}
