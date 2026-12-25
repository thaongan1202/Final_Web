package com.utecommerce.dto.shipper;

import com.utecommerce.entity.OrderStatus;
import lombok.Getter;

import java.util.List;

@Getter
public enum ShipperTab {
    ASSIGNED("Đơn được gán cho tôi", OrderStatus.READY_FOR_PICKUP),
    POOL("Kho đơn chờ nhận", OrderStatus.READY_FOR_PICKUP),
    DELIVERING("Đang giao", OrderStatus.PICKED_UP, OrderStatus.SHIPPED),
    HISTORY("Lịch sử", OrderStatus.DELIVERED, OrderStatus.CANCELLED, OrderStatus.RETURNED);

    private final String label;
    private final List<OrderStatus> statuses;

    ShipperTab(String label, OrderStatus... statuses) {
        this.label = label;
        this.statuses = List.of(statuses);
    }
}
