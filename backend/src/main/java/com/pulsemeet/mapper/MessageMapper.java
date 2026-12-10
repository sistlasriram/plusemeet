package com.pulsemeet.mapper;

import com.pulsemeet.dto.chat.MessageDto;
import com.pulsemeet.dto.chat.ReactionDto;
import com.pulsemeet.dto.chat.ReplySnapshotDto;
import com.pulsemeet.dto.media.AttachmentDto;
import com.pulsemeet.dto.media.LinkPreviewDto;
import com.pulsemeet.model.Message;
import com.pulsemeet.model.User;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Set;

@Component
public class MessageMapper {

    public MessageDto toDto(Message message, Map<String, User> userMap) {
        return toDto(message, userMap, null);
    }

    public MessageDto toDto(Message message, Map<String, User> userMap, Map<String, Message> replyMap) {
        User sender = userMap != null ? userMap.get(message.getSenderId()) : null;
        Message replyMsg = (replyMap != null && message.getReplyToId() != null)
                ? replyMap.get(message.getReplyToId())
                : null;
        User replySender = (replyMsg != null && userMap != null)
                ? userMap.get(replyMsg.getSenderId())
                : null;
        return toDto(message, sender, replyMsg, replySender);
    }

    public MessageDto toDto(Message message, User sender) {
        return toDto(message, sender, null, null);
    }

    public MessageDto toDto(Message message, User sender, Message replyMsg, User replySender) {
        String content = message.isDeletedForEveryone() ? "" : message.getContent();

        ReplySnapshotDto replyDto = null;
        if (replyMsg != null) {
            String preview = replyMsg.isDeletedForEveryone()
                    ? "Message deleted"
                    : (replyMsg.getContent() != null && replyMsg.getContent().length() > 100
                        ? replyMsg.getContent().substring(0, 100) + "..."
                        : replyMsg.getContent());
            replyDto = new ReplySnapshotDto(
                    replyMsg.getId(),
                    replyMsg.getSenderId(),
                    replySender != null ? replySender.getName() : "Unknown User",
                    replyMsg.getType(),
                    preview,
                    replyMsg.isDeletedForEveryone()
            );
        }

        List<ReactionDto> reactionDtos = message.getReactions() == null
                ? List.of()
                : message.getReactions().stream()
                    .filter(r -> r.getUserIds() != null && !r.getUserIds().isEmpty())
                    .map(r -> new ReactionDto(r.getEmoji(), r.getUserIds()))
                    .toList();

        List<AttachmentDto> attachmentDtos = (message.isDeletedForEveryone() || message.getAttachments() == null)
                ? List.of()
                : message.getAttachments().stream()
                    .map(a -> new AttachmentDto(
                            a.getUrl(),
                            a.getFileName(),
                            a.getMimeType(),
                            a.getSizeBytes(),
                            a.getDurationSeconds()
                    ))
                    .toList();

        LinkPreviewDto linkPreviewDto = null;
        if (!message.isDeletedForEveryone() && message.getLinkPreview() != null) {
            Message.LinkPreview lp = message.getLinkPreview();
            linkPreviewDto = new LinkPreviewDto(lp.getUrl(), lp.getTitle(), lp.getDescription(), lp.getImageUrl());
        }

        return new MessageDto(
                message.getId(),
                message.getChatId(),
                message.getSenderId(),
                sender != null ? sender.getName() : "Unknown User",
                sender != null ? sender.getAvatarUrl() : null,
                message.getClientMessageId(),
                message.getType(),
                content,
                attachmentDtos,
                linkPreviewDto,
                message.isEncrypted(),
                message.getEncryptionIv(),
                message.getPollId(),
                message.getReplyToId(),
                replyDto,
                message.getForwardedFrom(),
                message.getMentions() != null ? message.getMentions() : List.of(),
                reactionDtos,
                message.getDeliveredTo() != null ? message.getDeliveredTo() : Set.of(),
                message.getSeenBy() != null ? message.getSeenBy() : Set.of(),
                message.getEditedAt(),
                message.isDeletedForEveryone(),
                message.getCreatedAt()
        );
    }
}
