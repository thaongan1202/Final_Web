package com.utecommerce.dto.chat;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

public record ChatConversationDTO(Long id, String customerName, String customerEmail,
                                  String lastMessagePreview, Instant lastMessageAt, long unreadCount) {

    /** Dùng trong câu JPQL của ChatConversationRepository. */
    public ChatConversationDTO(Long id, String customerName, String customerEmail,
                               String lastMessagePreview, LocalDateTime lastMessageAt, Long unreadCount) {
        this(id, customerName, customerEmail, lastMessagePreview,
                lastMessageAt == null ? null : lastMessageAt.atZone(ZoneId.systemDefault()).toInstant(),
                unreadCount == null ? 0 : unreadCount);
    }
}
