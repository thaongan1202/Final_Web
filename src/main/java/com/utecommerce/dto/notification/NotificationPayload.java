package com.utecommerce.dto.notification;

import com.utecommerce.entity.NotificationType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Minimal WebSocket STOMP payload (Section 05.5 & 08.7):
 * Strictly excludes PII (no email, phone, address, token, or full order object).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class NotificationPayload {
    private Long notificationId;
    private NotificationType type;
    private Long referenceId;
    private String referenceUrl;
    private String title;
    private String message;
    private LocalDateTime createdAt;
}
