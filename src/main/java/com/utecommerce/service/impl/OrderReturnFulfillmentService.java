package com.utecommerce.service.impl;

import com.utecommerce.service.OrderReturnFulfillmentContract;
import com.utecommerce.service.OrderService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;

/**
 * Phía M3 của hợp đồng M3-M4, tự thay thế DefaultOrderReturnFulfillmentContract (@Fallback).
 * M4 đã cộng tiền vào ví khách và trừ ví Shop, nên ở đây chỉ đổi trạng thái đơn và hoàn tồn kho.
 */
@Service
@RequiredArgsConstructor
public class OrderReturnFulfillmentService implements OrderReturnFulfillmentContract {

    private final OrderService orderService;

    @Override
    public void onReturnRequested(Long orderId, Long returnRequestId, Long userId) {
        orderService.markReturnRequested(orderId, userId);
    }

    @Override
    public void onReturnApproved(Long orderId, Long returnRequestId, BigDecimal refundAmount, Long adminUserId) {
        orderService.completeReturn(orderId, adminUserId);
    }

    @Override
    public void onReturnRejected(Long orderId, Long returnRequestId, Long actorUserId, String decisionNote) {
        orderService.revertReturnRequested(orderId, actorUserId, decisionNote);
    }
}
