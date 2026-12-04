package com.utecommerce.service.impl;

import com.utecommerce.service.OrderReturnFulfillmentContract;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Fallback;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

/**
 * Default fallback implementation of OrderReturnFulfillmentContract.
 * Automatically yields if M3 registers its own OrderReturnFulfillmentContract bean
 * handling stock restoration and payment refund reconciliation.
 */
@Component
@Fallback
@Slf4j
public class DefaultOrderReturnFulfillmentContract implements OrderReturnFulfillmentContract {

    @Override
    public void onReturnApproved(Long orderId, Long returnRequestId, BigDecimal refundAmount, Long adminUserId) {
        log.info("M3-M4 Contract invoked: returnRequestId={} approved for orderId={} with refundAmount={} by adminUserId={}",
                returnRequestId, orderId, refundAmount, adminUserId);
    }
}
