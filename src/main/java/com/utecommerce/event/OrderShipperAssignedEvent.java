package com.utecommerce.event;

import java.time.LocalDateTime;

/** Fired when Admin/Manager or Vendor assigns a shipper to an order. */
public record OrderShipperAssignedEvent(
        Long orderId,
        String orderCode,
        Long shipperId,
        LocalDateTime assignedAt
) {
}
