package com.pulsemeet.service;

import com.pulsemeet.dto.user.E2eeBackupDto;
import com.pulsemeet.dto.user.E2eeBackupRequest;
import com.pulsemeet.dto.user.UpdateProfileRequest;
import com.pulsemeet.dto.user.UserSummaryDto;
import com.pulsemeet.exception.BadRequestException;
import com.pulsemeet.exception.ResourceNotFoundException;
import com.pulsemeet.mapper.UserMapper;
import com.pulsemeet.model.User;
import com.pulsemeet.repository.UserRepository;
import com.pulsemeet.security.InputSanitizer;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.regex.Pattern;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final UserMapper userMapper;
    private final InputSanitizer inputSanitizer;

    public UserService(UserRepository userRepository, UserMapper userMapper, InputSanitizer inputSanitizer) {
        this.userRepository = userRepository;
        this.userMapper = userMapper;
        this.inputSanitizer = inputSanitizer;
    }

    public UserSummaryDto getProfile(String userId) {
        User user = getUserEntityById(userId);
        return userMapper.toSummaryDto(user);
    }

    public UserSummaryDto updateProfile(String userId, UpdateProfileRequest request) {
        User user = getUserEntityById(userId);

        if (request.name() != null) {
            String cleanName = inputSanitizer.sanitizePlainText(request.name());
            if (cleanName == null || cleanName.length() < 2) {
                throw new BadRequestException("INVALID_NAME", "Name must contain at least 2 valid characters");
            }
            user.setName(cleanName);
        }

        if (request.about() != null) {
            user.setAbout(inputSanitizer.sanitizePlainText(request.about()));
        }

        if (request.avatarUrl() != null) {
            if (request.avatarUrl().isBlank()) {
                user.setAvatarUrl(null);
            } else {
                String cleanUrl = inputSanitizer.sanitizeUrl(request.avatarUrl());
                if (cleanUrl == null) {
                    throw new BadRequestException("INVALID_AVATAR_URL", "Avatar URL must be a valid http or https URL");
                }
                user.setAvatarUrl(cleanUrl);
            }
        }

        user = userRepository.save(user);
        return userMapper.toSummaryDto(user);
    }

    public List<UserSummaryDto> searchUsers(String query, String currentUserId, int limit) {
        if (query == null || query.isBlank()) {
            return List.of();
        }
        int boundedLimit = Math.min(Math.max(limit, 1), 30);
        String escapedRegex = Pattern.quote(query.trim());
        return userRepository
                .searchUsersExcludingSelf(escapedRegex, currentUserId, PageRequest.of(0, boundedLimit))
                .stream()
                .map(userMapper::toSummaryDto)
                .toList();
    }

    public UserSummaryDto blockUser(String currentUserId, String targetUserId) {
        if (currentUserId.equals(targetUserId)) {
            throw new BadRequestException("SELF_BLOCK_NOT_ALLOWED", "Cannot block yourself");
        }
        getUserEntityById(targetUserId);
        User current = getUserEntityById(currentUserId);
        if (current.getBlockedUserIds() == null) {
            current.setBlockedUserIds(new HashSet<>());
        }
        current.getBlockedUserIds().add(targetUserId);
        current = userRepository.save(current);
        return userMapper.toSummaryDto(current);
    }

    public UserSummaryDto unblockUser(String currentUserId, String targetUserId) {
        User current = getUserEntityById(currentUserId);
        if (current.getBlockedUserIds() != null) {
            current.getBlockedUserIds().remove(targetUserId);
            current = userRepository.save(current);
        }
        return userMapper.toSummaryDto(current);
    }

    public UserSummaryDto updatePublicKey(String userId, String publicKeyJwk) {
        User user = getUserEntityById(userId);
        user.setPublicKeyJwk(publicKeyJwk.trim());
        user = userRepository.save(user);
        return userMapper.toSummaryDto(user);
    }

    public String getPublicKey(String targetUserId) {
        return getUserEntityById(targetUserId).getPublicKeyJwk();
    }

    public UserSummaryDto saveE2eeKeyBackup(String userId, E2eeBackupRequest request) {
        User user = getUserEntityById(userId);
        user.setE2eeKeyBackup(request.encryptedBackup().trim());
        user.setPublicKeyJwk(request.publicKeyJwk().trim());
        user.setE2eeKeyBackupUpdatedAt(Instant.now());
        user = userRepository.save(user);
        return userMapper.toSummaryDto(user);
    }

    public E2eeBackupDto getE2eeKeyBackup(String userId) {
        User user = getUserEntityById(userId);
        if (user.getE2eeKeyBackup() == null || user.getE2eeKeyBackup().isBlank()) {
            throw new ResourceNotFoundException("E2EE_BACKUP_NOT_FOUND", "No encrypted E2EE key backup found");
        }
        return new E2eeBackupDto(
                user.getE2eeKeyBackup(),
                user.getPublicKeyJwk(),
                user.getE2eeKeyBackupUpdatedAt()
        );
    }

    public User getUserEntityById(String userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("USER_NOT_FOUND", "User not found"));
    }
}
