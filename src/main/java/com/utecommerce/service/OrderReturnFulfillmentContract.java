package com.utecommerce.service;

import java.math.BigDecimal;

/**
 * M3-M4 Integration Contract:
 * Per UTECommerce architecture (Section 08.6), M4 (Returns) owns ReturnRequest lifecycle
 * and MUST NOT directly mutate Order fulfillment status or ProductVariant stock.
 * Instead, M4 notifies M3 through this contract when a return is approved so M3 can execute
 * stock restoration and payment refund side effects cleanly.
 */
public interface OrderReturnFulfillmentContract {

    default void onReturnRequested(Long orderId, Long returnRequestId, Long userId) {
    }

    void onReturnApproved(Long orderId, Long returnRequestId, BigDecimal refundAmount, Long adminUserId);

    default void onReturnRejected(Long orderId, Long returnRequestId, Long actorUserId, String decisionNote) {
    }
}
