package com.pulsemeet.repository;

import com.pulsemeet.model.RefreshToken;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface RefreshTokenRepository extends MongoRepository<RefreshToken, String> {

    Optional<RefreshToken> findByTokenHash(String tokenHash);

    List<RefreshToken> findByFamilyIdAndRevokedFalse(String familyId);

    List<RefreshToken> findByUserIdAndRevokedFalse(String userId);
}
