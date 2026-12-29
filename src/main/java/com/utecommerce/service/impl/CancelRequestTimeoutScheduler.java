package com.utecommerce.service.impl;

import com.utecommerce.repository.OrderRepository;
import com.utecommerce.service.OrderService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

/**
 * Tự động duyệt yêu cầu hủy đơn của khách hàng nếu Shop/Sàn không phản hồi quá 48 giờ
 * và đơn hàng vẫn chưa giao thành công.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class CancelRequestTimeoutScheduler {

    private final OrderRepository orderRepository;
    private final OrderService orderService;

    @Value("${utecommerce.order.cancel-request-timeout-hours:48}")
    private int timeoutHours;

    @Scheduled(initialDelay = 120_000, fixedDelay = 300_000)
    public void autoApproveExpiredCancelRequests() {
        LocalDateTime cutoff = LocalDateTime.now().minusHours(timeoutHours);
        for (Long orderId : orderRepository.findExpiredPendingCancelRequestOrderIds(cutoff)) {
            try {
                orderService.autoApproveOverdueCancelRequest(orderId);
            } catch (RuntimeException ex) {
                log.warn("Could not auto-approve overdue cancel request for order id={}: {}", orderId, ex.getMessage());
            }
        }
    }
}
