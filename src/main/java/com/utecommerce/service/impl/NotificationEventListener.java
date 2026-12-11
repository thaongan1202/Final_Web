package com.utecommerce.service.impl;

import com.utecommerce.entity.NotificationType;
import com.utecommerce.entity.OrderStatus;
import com.utecommerce.event.OrderCreatedEvent;
import com.utecommerce.event.OrderStatusChangedEvent;
import com.utecommerce.event.ReturnDecisionEvent;
import com.utecommerce.event.ReturnRequestedEvent;
import com.utecommerce.repository.OrderRepository;
import com.utecommerce.service.NotificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Listens to domain events from M2/M3 (Order, Vendor, Shipper) and M4 (Returns)
 * and persists + pushes realtime notifications via NotificationService after DB commit.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class NotificationEventListener {

    private final NotificationService notificationService;
    private final OrderRepository orderRepository;

    @EventListener
    public void handleOrderCreated(OrderCreatedEvent event) {
        log.debug("Handling OrderCreatedEvent for orderCode={}", event.orderCode());
        notificationService.notifyAdmins(
                NotificationType.NEW_ORDER,
                event.orderId(),
                "/admin/dashboard",
                "Đơn hàng mới #" + event.orderCode(),
                "Vừa có đơn hàng mới " + event.orderCode() + " trên sàn UTECommerce."
        );
        if (event.userId() != null) {
            notificationService.notifyUser(
                    event.userId(),
                    NotificationType.ORDER_STATUS_CHANGED,
                    event.orderId(),
                    "/account/notifications",
                    "Đặt hàng thành công #" + event.orderCode(),
                    "Đơn hàng " + event.orderCode() + " đã được tiếp nhận và đang chờ Shop xác nhận."
            );
        }
        if (event.orderId() != null) {
            orderRepository.findById(event.orderId()).ifPresent(order -> {
                if (order.getStore() != null && order.getStore().getOwner() != null) {
                    notificationService.notifyUser(
                            order.getStore().getOwner().getId(),
                            NotificationType.NEW_ORDER,
                            order.getId(),
                            "/vendor/orders",
                            "Shop có đơn hàng mới #" + event.orderCode(),
                            "Shop \"" + order.getStore().getName() + "\" vừa nhận đơn hàng mới #" + event.orderCode() + "."
                    );
                }
            });
        }
    }

    @EventListener
    public void handleOrderStatusChanged(OrderStatusChangedEvent event) {
        String statusLabel = toStatusLabel(event.toStatus());
        if (event.userId() != null) {
            String extra = event.toStatus() == OrderStatus.DELIVERED
                    ? " Bạn có thể đánh giá sản phẩm (≥ 50 ký tự) hoặc gửi yêu cầu đổi trả nếu cần."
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
        if (event.orderId() != null && event.toStatus() == OrderStatus.READY_FOR_PICKUP) {
            orderRepository.findById(event.orderId()).ifPresent(order -> {
                if (order.getShipper() != null) {
                    notificationService.notifyUser(
                            order.getShipper().getId(),
                            NotificationType.SHIPPER_ASSIGNED,
                            order.getId(),
                            "/shipper/orders",
                            "Đơn hàng được phân công giao #" + event.orderCode(),
                            "Bạn vừa được phân công lấy và giao đơn hàng #" + event.orderCode() + "."
                    );
                }
            });
        }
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
        if (event.orderId() != null) {
            orderRepository.findById(event.orderId()).ifPresent(order -> {
                if (order.getStore() != null && order.getStore().getOwner() != null) {
                    notificationService.notifyUser(
                            order.getStore().getOwner().getId(),
                            NotificationType.RETURN_REQUESTED,
                            event.returnRequestId(),
                            "/vendor/orders",
                            "Yêu cầu đổi trả đơn #" + event.orderCode(),
                            "Khách hàng gửi yêu cầu đổi trả cho đơn #" + event.orderCode() + " của Shop bạn."
                    );
                }
            });
        }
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
                    "Yêu cầu đổi trả đơn hàng " + event.orderCode() + " đã được chấp thuận và hoàn tiền về ví. "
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
            case READY_FOR_PICKUP -> "Sẵn sàng lấy hàng";
            case PICKED_UP -> "Đã lấy hàng";
            case SHIPPED -> "Đang giao hàng";
            case DELIVERED -> "Đã giao hàng";
            case CANCELLED -> "Đã hủy";
            case RETURN_REQUESTED -> "Yêu cầu đổi trả";
            case RETURNED -> "Đã trả hàng - hoàn tiền";
        };
    }
}
