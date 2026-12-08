package com.utecommerce.service;

import com.utecommerce.dto.notification.NotificationResponse;
import com.utecommerce.entity.NotificationType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface NotificationService {

    NotificationResponse notifyUser(
            Long userId,
            NotificationType type,
            Long referenceId,
            String referenceUrl,
            String title,
            String message);

    NotificationResponse notifyAdmins(
            NotificationType type,
            Long referenceId,
            String referenceUrl,
            String title,
            String message);

    Page<NotificationResponse> getUserNotifications(Long userId, boolean unreadOnly, Pageable pageable);

    long countUnreadUserNotifications(Long userId);

    NotificationResponse markUserNotificationAsRead(Long notificationId, Long userId);

    int markAllUserNotificationsAsRead(Long userId);

    Page<NotificationResponse> getAdminNotifications(boolean unreadOnly, Pageable pageable);

    long countUnreadAdminNotifications();

    NotificationResponse markAdminNotificationAsRead(Long notificationId);

    int markAllAdminNotificationsAsRead();

    void sendSystemAnnouncement(String title, String message, String targetEmail);
}
