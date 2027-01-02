package com.utecommerce.dto.chat;

import com.utecommerce.entity.ChatMessage;

import java.time.Instant;
import java.time.ZoneId;

/** createdAt là Instant để trình duyệt tự đổi sang giờ của người xem, dù server chạy giờ UTC. */
public record ChatMessageDTO(Long id, Long conversationId, boolean fromStaff, String senderName,
                             String content, Instant createdAt) {

    public static ChatMessageDTO from(ChatMessage message) {
        return new ChatMessageDTO(message.getId(), message.getConversation().getId(), message.isFromStaff(),
                message.getSender().getFullName(), message.getContent(),
                message.getCreatedAt().atZone(ZoneId.systemDefault()).toInstant());
    }
}
