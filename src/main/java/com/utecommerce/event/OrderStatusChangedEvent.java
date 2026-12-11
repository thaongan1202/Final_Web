package com.utecommerce.event;

import com.utecommerce.entity.OrderStatus;

import java.time.LocalDateTime;

/**
 * Integration event published by M3 (Order) when an order transitions to a new status.
 */
public record OrderStatusChangedEvent(
        Long orderId,
        String orderCode,
        Long userId,
        OrderStatus fromStatus,
        OrderStatus toStatus,
        LocalDateTime occurredAt
) {
}
