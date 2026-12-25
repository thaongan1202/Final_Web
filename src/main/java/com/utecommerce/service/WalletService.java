package com.utecommerce.service;

import com.utecommerce.entity.Order;

import java.math.BigDecimal;

/** Cộng tiền vào ví nội bộ kèm bản ghi WalletTransaction. Luôn chạy trong transaction của nghiệp vụ gọi nó. */
public interface WalletService {

    /** Hoàn tiền đơn đã thanh toán online về ví khách. */
    void refundToCustomer(Order order, BigDecimal amount, String note);

    /** Cộng tiền đơn đã giao (sau chiết khấu sàn) vào ví Shop. */
    void settleToStore(Order order);
}
