package com.utecommerce.service;

import com.utecommerce.entity.PaymentMethod;

import java.math.BigDecimal;
import java.util.Map;

/**
 * Strategy contract for M3 (Quế Trân) to plug in COD, VNPAY Sandbox (HMAC-SHA512),
 * and MoMo Sandbox (HMAC-SHA256) cleanly without coupling OrderService to gateway specifics.
 */
public interface PaymentGateway {

    boolean supports(PaymentMethod method);

    String createPaymentUrl(String orderGroupCode, BigDecimal totalAmount, String clientIp, String orderInfo);

    boolean verifyCallbackSignature(Map<String, String> callbackParams);
}
