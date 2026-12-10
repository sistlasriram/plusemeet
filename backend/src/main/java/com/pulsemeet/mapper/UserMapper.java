package com.pulsemeet.mapper;

import com.pulsemeet.dto.user.UserSummaryDto;
import com.pulsemeet.model.User;
import org.springframework.stereotype.Component;

import java.util.Set;

@Component
public class UserMapper {

    public UserSummaryDto toSummaryDto(User user) {
        if (user == null) {
            return null;
        }
        return new UserSummaryDto(
                user.getId(),
                user.getName(),
                user.getEmail(),
                user.getAvatarUrl(),
                user.getAbout(),
                user.isEmailVerified(),
                user.getRoles(),
                user.getBlockedUserIds() != null ? user.getBlockedUserIds() : Set.of(),
                user.getPublicKeyJwk(),
                user.getE2eeKeyBackup() != null && !user.getE2eeKeyBackup().isBlank(),
                user.getCreatedAt()
        );
    }
}
