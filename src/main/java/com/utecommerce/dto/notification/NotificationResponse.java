package com.utecommerce.dto.notification;

import com.utecommerce.entity.NotificationAudience;
import com.utecommerce.entity.NotificationType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class NotificationResponse {
    private Long id;
    private NotificationAudience audience;
    private NotificationType type;
    private Long referenceId;
    private String referenceUrl;
    private String title;
    private String message;
    private boolean read;
    private LocalDateTime readAt;
    private LocalDateTime createdAt;
}
