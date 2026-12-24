package com.utecommerce.dto.payment;

import java.math.BigDecimal;

/** Dữ liệu callback đã chuẩn hóa, không phụ thuộc VNPAY hay MoMo. */
public record PaymentCallback(
        String transactionRef,
        BigDecimal amount,
        Outcome outcome,
        String gatewayTransactionId
) {
    public enum Outcome { SUCCESS, FAILED, PROCESSING }
}
