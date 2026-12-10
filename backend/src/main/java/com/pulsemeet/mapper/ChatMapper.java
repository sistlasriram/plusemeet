package com.pulsemeet.mapper;

import com.pulsemeet.dto.chat.ChatDto;
import com.pulsemeet.dto.chat.ChatMemberDto;
import com.pulsemeet.dto.chat.LastMessageSnapshotDto;
import com.pulsemeet.dto.user.UserSummaryDto;
import com.pulsemeet.model.Chat;
import com.pulsemeet.model.ChatType;
import com.pulsemeet.model.User;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

@Component
public class ChatMapper {

    private final UserMapper userMapper;

    public ChatMapper(UserMapper userMapper) {
        this.userMapper = userMapper;
    }

    public ChatDto toDto(Chat chat, String viewerUserId, Map<String, User> userMap) {
        return toDto(chat, viewerUserId, userMap, 0L);
    }

    public ChatDto toDto(Chat chat, String viewerUserId, Map<String, User> userMap, long unreadCount) {
        List<ChatMemberDto> memberDtos = chat.getMembers().stream()
                .map(m -> {
                    UserSummaryDto userDto = userMapper.toSummaryDto(userMap.get(m.getUserId()));
                    return new ChatMemberDto(
                            m.getUserId(),
                            m.getRole(),
                            m.getJoinedAt(),
                            m.getLastReadMessageId(),
                            m.isMuted(),
                            userDto
                    );
                })
                .toList();

        String displayName = chat.getName();
        String displayAvatar = chat.getAvatar();

        if (chat.getType() == ChatType.DIRECT) {
            ChatMemberDto peer = memberDtos.stream()
                    .filter(m -> !m.userId().equals(viewerUserId))
                    .findFirst()
                    .orElse(null);
            if (peer != null && peer.user() != null) {
                displayName = peer.user().name();
                displayAvatar = peer.user().avatarUrl();
            }
        }

        LastMessageSnapshotDto lastMessageDto = null;
        if (chat.getLastMessageSnapshot() != null) {
            Chat.LastMessageSnapshot snap = chat.getLastMessageSnapshot();
            lastMessageDto = new LastMessageSnapshotDto(
                    snap.getMessageId(),
                    snap.getSenderId(),
                    snap.getSenderName(),
                    snap.getType(),
                    snap.getContentPreview(),
                    snap.getCreatedAt()
            );
        }

        return new ChatDto(
                chat.getId(),
                chat.getType(),
                displayName,
                displayAvatar,
                memberDtos,
                chat.getPinnedMessageIds() != null ? chat.getPinnedMessageIds() : List.of(),
                unreadCount,
                lastMessageDto,
                chat.getUpdatedAt(),
                chat.getCreatedAt()
        );
    }
}
