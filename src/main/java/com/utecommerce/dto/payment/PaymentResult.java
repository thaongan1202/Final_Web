package com.utecommerce.dto.payment;

/** Kết quả xử lý callback thanh toán. orderGroupCode null khi callback không hợp lệ. */
public record PaymentResult(Code code, String orderGroupCode) {

    public enum Code {
        PAID,
        FAILED,
        PROCESSING,
        ALREADY_PAID,
        ALREADY_FAILED,
        NOT_FOUND,
        INVALID_AMOUNT,
        INVALID_SIGNATURE
    }

    public boolean isPaid() {
        return code == Code.PAID || code == Code.ALREADY_PAID;
    }
}
