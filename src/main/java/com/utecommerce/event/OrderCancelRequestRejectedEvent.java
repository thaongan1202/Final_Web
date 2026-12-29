package com.utecommerce.event;

import java.time.LocalDateTime;

/** Fired when Shop/Admin/Shipper rejects a customer's cancel request so the order continues shipping. */
public record OrderCancelRequestRejectedEvent(
        Long orderId,
        String orderCode,
        Long customerId,
        String responseNote,
        LocalDateTime resolvedAt
) {
}
