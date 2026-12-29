package com.utecommerce.event;

import java.time.LocalDateTime;

/** Fired when a customer submits a cancel request that requires Shop/Admin/Shipper review (48h). */
public record OrderCancelRequestedEvent(
        Long orderId,
        String orderCode,
        Long customerId,
        Long storeOwnerId,
        Long shipperId,
        String reason,
        LocalDateTime requestedAt
) {
}
