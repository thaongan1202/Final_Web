package com.utecommerce.event;

import java.time.LocalDateTime;

/**
 * Integration event published by M3 (Order) when a new order is placed.
 * Consumed by M4 (Notification) to persist & push realtime notifications after commit.
 */
public record OrderCreatedEvent(
        Long orderId,
        String orderCode,
        Long userId,
        LocalDateTime occurredAt
) {
}
