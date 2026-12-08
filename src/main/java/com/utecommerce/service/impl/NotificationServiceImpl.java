package com.utecommerce.service.impl;

import com.utecommerce.common.exception.BusinessException;
import com.utecommerce.dto.notification.NotificationPayload;
import com.utecommerce.dto.notification.NotificationResponse;
import com.utecommerce.entity.Notification;
import com.utecommerce.entity.NotificationAudience;
import com.utecommerce.entity.NotificationType;
import com.utecommerce.entity.Role;
import com.utecommerce.entity.User;
import com.utecommerce.repository.NotificationRepository;
import com.utecommerce.repository.UserRepository;
import com.utecommerce.service.NotificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class NotificationServiceImpl implements NotificationService {

    public static final String USER_QUEUE_DESTINATION = "/queue/notifications";
    public static final String ADMIN_TOPIC_DESTINATION = "/topic/admin/notifications";

    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;
    private final SimpMessagingTemplate messagingTemplate;
    private final Clock clock;

    @Override
    @Transactional
    public NotificationResponse notifyUser(
            Long userId,
            NotificationType type,
            Long referenceId,
            String referenceUrl,
            String title,
            String message) {
        User recipient = userRepository.findById(userId)
                .orElseThrow(() -> BusinessException.notFound("Không tìm thấy người nhận thông báo."));

        Notification notification = Notification.builder()
                .user(recipient)
                .audience(NotificationAudience.USER)
                .type(type)
                .referenceId(referenceId)
                .referenceUrl(referenceUrl)
                .title(title)
                .message(message)
                .build();

        Notification saved = notificationRepository.saveAndFlush(notification);
        NotificationPayload payload = toPayload(saved);
        String recipientEmail = recipient.getEmail();

        dispatchAfterCommit(() -> {
            log.debug("Pushing STOMP notification id={} to user={}", payload.getNotificationId(), recipientEmail);
            messagingTemplate.convertAndSendToUser(recipientEmail, USER_QUEUE_DESTINATION, payload);
        });

        return toResponse(saved);
    }

    @Override
    @Transactional
    public NotificationResponse notifyAdmins(
            NotificationType type,
            Long referenceId,
            String referenceUrl,
            String title,
            String message) {
        Notification notification = Notification.builder()
                .user(null)
                .audience(NotificationAudience.ADMIN)
                .type(type)
                .referenceId(referenceId)
                .referenceUrl(referenceUrl)
                .title(title)
                .message(message)
                .build();

        Notification saved = notificationRepository.saveAndFlush(notification);
        NotificationPayload payload = toPayload(saved);

        dispatchAfterCommit(() -> {
            log.debug("Pushing STOMP admin notification id={}", payload.getNotificationId());
            messagingTemplate.convertAndSend(ADMIN_TOPIC_DESTINATION, payload);
        });

        return toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<NotificationResponse> getUserNotifications(Long userId, boolean unreadOnly, Pageable pageable) {
        Page<Notification> page = unreadOnly
                ? notificationRepository.findByUserIdAndAudienceAndReadAtIsNullOrderByCreatedAtDescIdDesc(
                        userId, NotificationAudience.USER, pageable)
                : notificationRepository.findByUserIdAndAudienceOrderByCreatedAtDescIdDesc(
                        userId, NotificationAudience.USER, pageable);
        return page.map(this::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public long countUnreadUserNotifications(Long userId) {
        return notificationRepository.countByUserIdAndAudienceAndReadAtIsNull(userId, NotificationAudience.USER);
    }

    @Override
    @Transactional
    public NotificationResponse markUserNotificationAsRead(Long notificationId, Long userId) {
        Notification notification = notificationRepository.findById(notificationId)
                .orElseThrow(() -> BusinessException.notFound("Không tìm thấy thông báo."));
        if (notification.getAudience() != NotificationAudience.USER
                || notification.getUser() == null
                || !notification.getUser().getId().equals(userId)) {
            throw BusinessException.forbidden("Bạn không có quyền thao tác trên thông báo này.");
        }
        if (notification.getReadAt() == null) {
            notification.setReadAt(LocalDateTime.now(clock));
            notification = notificationRepository.saveAndFlush(notification);
        }
        return toResponse(notification);
    }

    @Override
    @Transactional
    public int markAllUserNotificationsAsRead(Long userId) {
        return notificationRepository.markAllUserNotificationsAsRead(userId, LocalDateTime.now(clock));
    }

    @Override
    @Transactional(readOnly = true)
    public Page<NotificationResponse> getAdminNotifications(boolean unreadOnly, Pageable pageable) {
        Page<Notification> page = unreadOnly
                ? notificationRepository.findByAudienceAndReadAtIsNullOrderByCreatedAtDescIdDesc(
                        NotificationAudience.ADMIN, pageable)
                : notificationRepository.findByAudienceOrderByCreatedAtDescIdDesc(
                        NotificationAudience.ADMIN, pageable);
        return page.map(this::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public long countUnreadAdminNotifications() {
        return notificationRepository.countByAudienceAndReadAtIsNull(NotificationAudience.ADMIN);
    }

    @Override
    @Transactional
    public NotificationResponse markAdminNotificationAsRead(Long notificationId) {
        Notification notification = notificationRepository.findById(notificationId)
                .orElseThrow(() -> BusinessException.notFound("Không tìm thấy thông báo quản trị."));
        if (notification.getAudience() != NotificationAudience.ADMIN) {
            throw BusinessException.forbidden("Thông báo này không thuộc hộp thư quản trị.");
        }
        if (notification.getReadAt() == null) {
            notification.setReadAt(LocalDateTime.now(clock));
            notification = notificationRepository.saveAndFlush(notification);
        }
        return toResponse(notification);
    }

    @Override
    @Transactional
    public int markAllAdminNotificationsAsRead() {
        return notificationRepository.markAllAdminNotificationsAsRead(LocalDateTime.now(clock));
    }

    @Override
    @Transactional
    public void sendSystemAnnouncement(String title, String message, String targetEmail) {
        if (targetEmail != null && !targetEmail.isBlank()) {
            User target = userRepository.findByEmail(targetEmail.trim())
                    .orElseThrow(() -> BusinessException.notFound("Không tìm thấy người dùng với email: " + targetEmail));
            notifyUser(target.getId(), NotificationType.SYSTEM, null, "/account/notifications", title.trim(), message.trim());
            return;
        }

        List<User> activeCustomers = userRepository.findAll().stream()
                .filter(u -> Boolean.TRUE.equals(u.getActive()) && u.getRole() == Role.ROLE_USER)
                .toList();
        for (User customer : activeCustomers) {
            notifyUser(customer.getId(), NotificationType.SYSTEM, null, "/account/notifications", title.trim(), message.trim());
        }
        notifyAdmins(NotificationType.SYSTEM, null, "/admin/notifications", title.trim(), message.trim());
    }

    /**
     * Ensures realtime STOMP delivery only fires AFTER database transaction commits (T-WS-02 / M4-T10).
     */
    private void dispatchAfterCommit(Runnable pushAction) {
        if (TransactionSynchronizationManager.isSynchronizationActive()
                && TransactionSynchronizationManager.isActualTransactionActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    try {
                        pushAction.run();
                    } catch (Exception ex) {
                        log.warn("Failed to push STOMP notification after commit: {}", ex.getMessage());
                    }
                }
            });
        } else {
            try {
                pushAction.run();
            } catch (Exception ex) {
                log.warn("Failed to push STOMP notification: {}", ex.getMessage());
            }
        }
    }

    private NotificationPayload toPayload(Notification entity) {
        return NotificationPayload.builder()
                .notificationId(entity.getId())
                .type(entity.getType())
                .referenceId(entity.getReferenceId())
                .referenceUrl(entity.getReferenceUrl())
                .title(entity.getTitle())
                .message(entity.getMessage())
                .createdAt(entity.getCreatedAt())
                .build();
    }

    private NotificationResponse toResponse(Notification entity) {
        return NotificationResponse.builder()
                .id(entity.getId())
                .audience(entity.getAudience())
                .type(entity.getType())
                .referenceId(entity.getReferenceId())
                .referenceUrl(entity.getReferenceUrl())
                .title(entity.getTitle())
                .message(entity.getMessage())
                .read(entity.isRead())
                .readAt(entity.getReadAt())
                .createdAt(entity.getCreatedAt())
                .build();
    }
}
