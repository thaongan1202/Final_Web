package com.utecommerce.service.impl;

import com.utecommerce.entity.NotificationType;
import com.utecommerce.entity.OrderStatus;
import com.utecommerce.event.OrderCreatedEvent;
import com.utecommerce.event.OrderStatusChangedEvent;
import com.utecommerce.event.ReturnDecisionEvent;
import com.utecommerce.event.ReturnRequestedEvent;
import com.utecommerce.service.NotificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Listens to domain events from M3 (Order) and M4 (Returns) and persists + pushes
 * realtime notifications via NotificationService (which defers STOMP push to afterCommit).
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class NotificationEventListener {

    private final NotificationService notificationService;

    @EventListener
    public void handleOrderCreated(OrderCreatedEvent event) {
        log.debug("Handling OrderCreatedEvent for orderCode={}", event.orderCode());
        notificationService.notifyAdmins(
                NotificationType.NEW_ORDER,
                event.orderId(),
                "/admin/dashboard",
                "Đơn hàng mới #" + event.orderCode(),
                "Vừa có đơn hàng mới " + event.orderCode() + " đang chờ xác nhận."
        );
        if (event.userId() != null) {
            notificationService.notifyUser(
                    event.userId(),
                    NotificationType.ORDER_STATUS_CHANGED,
                    event.orderId(),
                    "/account/notifications",
                    "Đặt hàng thành công #" + event.orderCode(),
                    "Đơn hàng " + event.orderCode() + " đã được tiếp nhận và đang chờ xác nhận."
            );
        }
    }

    @EventListener
    public void handleOrderStatusChanged(OrderStatusChangedEvent event) {
        if (event.userId() == null) {
            return;
        }
        String statusLabel = toStatusLabel(event.toStatus());
        String extra = event.toStatus() == OrderStatus.DELIVERED
                ? " Bạn có thể đánh giá sản phẩm hoặc gửi yêu cầu đổi trả nếu cần."
                : "";
        notificationService.notifyUser(
                event.userId(),
                NotificationType.ORDER_STATUS_CHANGED,
                event.orderId(),
                "/account/notifications",
                "Cập nhật đơn hàng #" + event.orderCode(),
                "Đơn hàng " + event.orderCode() + " đã chuyển sang trạng thái: " + statusLabel + "." + extra
        );
    }

    @EventListener
    public void handleReturnRequested(ReturnRequestedEvent event) {
        notificationService.notifyAdmins(
                NotificationType.RETURN_REQUESTED,
                event.returnRequestId(),
                "/admin/returns",
                "Yêu cầu đổi trả mới #" + event.orderCode(),
                "Khách hàng vừa gửi yêu cầu đổi trả cho đơn hàng " + event.orderCode() + "."
        );
    }

    @EventListener
    public void handleReturnDecision(ReturnDecisionEvent event) {
        if (event.userId() == null) {
            return;
        }
        if (event.approved()) {
            notificationService.notifyUser(
                    event.userId(),
                    NotificationType.RETURN_APPROVED,
                    event.returnRequestId(),
                    "/account/returns",
                    "Yêu cầu đổi trả đã được duyệt #" + event.orderCode(),
                    "Yêu cầu đổi trả đơn hàng " + event.orderCode() + " đã được chấp thuận. "
                            + (event.decisionNote() != null ? event.decisionNote() : "")
            );
        } else {
            notificationService.notifyUser(
                    event.userId(),
                    NotificationType.RETURN_REJECTED,
                    event.returnRequestId(),
                    "/account/returns",
                    "Yêu cầu đổi trả bị từ chối #" + event.orderCode(),
                    "Yêu cầu đổi trả đơn hàng " + event.orderCode() + " chưa được chấp thuận. Lý do: "
                            + (event.decisionNote() != null ? event.decisionNote() : "Không đạt điều kiện đổi trả")
            );
        }
    }

    private String toStatusLabel(OrderStatus status) {
        if (status == null) {
            return "Không xác định";
        }
        return switch (status) {
            case PENDING_CONFIRMATION -> "Chờ xác nhận";
            case CONFIRMED -> "Đã xác nhận";
            case PROCESSING -> "Đang đóng gói";
            case SHIPPED -> "Đang giao hàng";
            case DELIVERED -> "Đã giao hàng";
            case CANCELLED -> "Đã hủy";
        };
    }
}
