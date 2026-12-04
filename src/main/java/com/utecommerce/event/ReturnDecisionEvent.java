package com.utecommerce.event;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Event published by M4 (Returns) when an admin approves or rejects a return request.
 */
public record ReturnDecisionEvent(
        Long returnRequestId,
        Long orderId,
        String orderCode,
        Long userId,
        boolean approved,
        BigDecimal refundAmount,
        String decisionNote,
        LocalDateTime occurredAt
) {
}
