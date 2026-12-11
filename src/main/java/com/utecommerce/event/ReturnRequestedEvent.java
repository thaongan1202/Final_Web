package com.utecommerce.event;

import java.time.LocalDateTime;

/**
 * Event published by M4 (Returns) when a customer submits a return request.
 */
public record ReturnRequestedEvent(
        Long returnRequestId,
        Long orderId,
        String orderCode,
        Long userId,
        LocalDateTime occurredAt
) {
}
