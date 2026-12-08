package com.utecommerce.m4;

import com.utecommerce.common.exception.BusinessException;
import com.utecommerce.dto.notification.NotificationPayload;
import com.utecommerce.dto.notification.NotificationResponse;
import com.utecommerce.entity.NotificationType;
import com.utecommerce.entity.Role;
import com.utecommerce.entity.User;
import com.utecommerce.repository.NotificationRepository;
import com.utecommerce.repository.UserRepository;
import com.utecommerce.service.NotificationService;
import com.utecommerce.service.impl.NotificationServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@SpringBootTest
@ActiveProfiles("test")
class NotificationServiceIntegrationTest {

    @Autowired
    private NotificationService notificationService;
    @Autowired
    private NotificationRepository notificationRepository;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private PlatformTransactionManager transactionManager;

    @MockitoBean
    private SimpMessagingTemplate messagingTemplate;

    private User customerA;
    private User customerB;

    @BeforeEach
    void setUp() {
        notificationRepository.deleteAll();
        customerA = ensureUser("notif-a@test.com", "Khách A");
        customerB = ensureUser("notif-b@test.com", "Khách B");
    }

    @Test
    @DisplayName("M4-T09: Offline notification persists, unread count and read state update with ownership check")
    void notificationPersistsAndUpdatesReadState() {
        NotificationResponse created = notificationService.notifyUser(
                customerA.getId(),
                NotificationType.ORDER_STATUS_CHANGED,
                99L,
                "/orders/99",
                "Đơn hàng #UTE-099 đang giao",
                "Đơn hàng của bạn đang được giao đến địa chỉ nhận hàng.");

        assertThat(notificationService.countUnreadUserNotifications(customerA.getId())).isEqualTo(1);
        Page<NotificationResponse> inbox = notificationService.getUserNotifications(
                customerA.getId(), false, PageRequest.of(0, 10));
        assertThat(inbox.getTotalElements()).isEqualTo(1);
        assertThat(inbox.getContent().get(0).isRead()).isFalse();

        // Customer B cannot read Customer A's notification
        assertThatThrownBy(() -> notificationService.markUserNotificationAsRead(created.getId(), customerB.getId()))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getStatus())
                .isEqualTo(HttpStatus.FORBIDDEN);

        // Customer A marks as read
        NotificationResponse readResp = notificationService.markUserNotificationAsRead(
                created.getId(), customerA.getId());
        assertThat(readResp.isRead()).isTrue();
        assertThat(readResp.getReadAt()).isNotNull();
        assertThat(notificationService.countUnreadUserNotifications(customerA.getId())).isZero();
    }

    @Test
    @DisplayName("M4-T10 / T-WS-02: STOMP push happens ONLY AFTER DB commit and never on rollback")
    void stompPushOccursOnlyAfterCommit() {
        TransactionTemplate txTemplate = new TransactionTemplate(transactionManager);

        // Case 1: Rollback -> NO DB record and NO STOMP push!
        txTemplate.executeWithoutResult(status -> {
            notificationService.notifyUser(
                    customerA.getId(),
                    NotificationType.ORDER_STATUS_CHANGED,
                    101L,
                    "/orders/101",
                    "Rollback test",
                    "Should never be pushed");
            // While still inside transaction, STOMP must NOT have been pushed yet
            verify(messagingTemplate, never()).convertAndSendToUser(any(), any(), any());
            status.setRollbackOnly();
        });

        assertThat(notificationRepository.count()).isZero();
        verify(messagingTemplate, never()).convertAndSendToUser(any(), any(), any());

        // Case 2: Commit -> DB record persisted BEFORE STOMP push, minimal payload pushed after commit
        txTemplate.executeWithoutResult(status -> {
            notificationService.notifyUser(
                    customerA.getId(),
                    NotificationType.ORDER_STATUS_CHANGED,
                    102L,
                    "/orders/102",
                    "Đơn hàng #UTE-102 đã xác nhận",
                    "Đơn hàng đã được cửa hàng xác nhận.");
            // Not pushed before commit
            verify(messagingTemplate, never()).convertAndSendToUser(any(), any(), any());
        });

        // After commit, DB record exists AND STOMP message was pushed once
        assertThat(notificationRepository.count()).isEqualTo(1);
        ArgumentCaptor<NotificationPayload> payloadCaptor = ArgumentCaptor.forClass(NotificationPayload.class);
        verify(messagingTemplate).convertAndSendToUser(
                eq(customerA.getEmail()),
                eq(NotificationServiceImpl.USER_QUEUE_DESTINATION),
                payloadCaptor.capture());

        NotificationPayload pushed = payloadCaptor.getValue();
        assertThat(pushed.getNotificationId()).isNotNull();
        assertThat(pushed.getType()).isEqualTo(NotificationType.ORDER_STATUS_CHANGED);
        assertThat(pushed.getReferenceId()).isEqualTo(102L);
        assertThat(pushed.getTitle()).isEqualTo("Đơn hàng #UTE-102 đã xác nhận");
    }

    private User ensureUser(String email, String fullName) {
        return userRepository.findByEmail(email).orElseGet(() -> userRepository.save(User.builder()
                .email(email)
                .password("encoded-pass")
                .fullName(fullName)
                .phone("0900000003")
                .role(Role.ROLE_USER)
                .active(true)
                .build()));
    }
}
