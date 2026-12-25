package com.utecommerce.service;

import com.utecommerce.dto.payment.PaymentCallback;
import com.utecommerce.entity.PaymentMethod;

import java.math.BigDecimal;
import java.util.Map;

/**
 * Strategy cho từng cổng thanh toán online: VNPAY Sandbox (HMAC-SHA512) và MoMo Sandbox (HMAC-SHA256).
 * COD không qua cổng nên không có implementation; xem PaymentService.
 */
public interface PaymentGateway {

    boolean supports(PaymentMethod method);

    /** False khi chưa điền khóa sandbox trong application-secret.yml. */
    boolean isConfigured();

    /** transactionRef phải khác nhau cho mỗi lần thanh toán, kể cả khi trả lại cùng một đơn. */
    String createPaymentUrl(String transactionRef, BigDecimal totalAmount, String clientIp, String orderInfo);

    boolean verifyCallbackSignature(Map<String, String> callbackParams);

    /** Chỉ gọi sau khi verifyCallbackSignature trả về true. */
    PaymentCallback parseCallback(Map<String, String> callbackParams);
}
