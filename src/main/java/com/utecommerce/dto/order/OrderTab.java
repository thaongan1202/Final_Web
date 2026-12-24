package com.utecommerce.dto.order;

import com.utecommerce.entity.OrderStatus;
import lombok.Getter;

import java.util.List;

/** Các tab lọc trong trang "Đơn mua của tôi". */
@Getter
public enum OrderTab {
    ALL("Tất cả", OrderStatus.values()),
    PENDING("Đơn mới", OrderStatus.PENDING_CONFIRMATION),
    CONFIRMED("Đã xác nhận", OrderStatus.CONFIRMED, OrderStatus.PROCESSING, OrderStatus.READY_FOR_PICKUP),
    SHIPPING("Đang giao", OrderStatus.PICKED_UP, OrderStatus.SHIPPED),
    DELIVERED("Đã giao", OrderStatus.DELIVERED),
    CANCELLED("Đã hủy", OrderStatus.CANCELLED),
    RETURNED("Trả hàng - Hoàn tiền", OrderStatus.RETURN_REQUESTED, OrderStatus.RETURNED);

    private final String label;
    private final List<OrderStatus> statuses;

    OrderTab(String label, OrderStatus... statuses) {
        this.label = label;
        this.statuses = List.of(statuses);
    }
}
