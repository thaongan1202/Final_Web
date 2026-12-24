package com.utecommerce.service.impl;

import com.utecommerce.repository.OrderRepository;
import com.utecommerce.service.OrderService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

/** Hủy đơn VNPAY/MoMo không trả tiền đúng hạn, để hàng không bị giữ mãi. */
@Component
@EnableScheduling
@RequiredArgsConstructor
@Slf4j
public class UnpaidOrderScheduler {

    private final OrderRepository orderRepository;
    private final OrderService orderService;

    @Value("${utecommerce.order.unpaid-timeout-minutes:30}")
    private int timeoutMinutes;

    @Scheduled(initialDelay = 60_000, fixedDelay = 60_000)
    public void cancelExpiredOrders() {
        // createdAt do JPA auditing ghi theo giờ hệ thống nên so sánh cũng theo giờ hệ thống
        for (Long orderId : orderRepository.findExpiredUnpaidOnlineOrderIds(
                LocalDateTime.now().minusMinutes(timeoutMinutes))) {
            try {
                orderService.cancelIfStillUnpaid(orderId);
            } catch (RuntimeException ex) {
                log.warn("Could not auto-cancel unpaid order id={}: {}", orderId, ex.getMessage());
            }
        }
    }
}
