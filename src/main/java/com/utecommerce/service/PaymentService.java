package com.utecommerce.service;

import com.utecommerce.dto.payment.PaymentResult;
import com.utecommerce.entity.Order;
import com.utecommerce.entity.PaymentMethod;

import java.util.Map;

public interface PaymentService {

    /** COD luôn dùng được; VNPAY/MoMo chỉ khi đã cấu hình khóa sandbox. */
    boolean isAvailable(PaymentMethod method);

    /** Tạo giao dịch mới cho cả nhóm đơn và trả về URL cổng thanh toán. */
    String startOnlinePayment(Long userId, String orderGroupCode, String clientIp);

    /** Dùng chung cho IPN và Return URL; gọi lặp lại nhiều lần vẫn chỉ ghi nhận một lần. */
    PaymentResult handleCallback(PaymentMethod method, Map<String, String> params);

    // Các bước gắn với vòng đời đơn hàng, chạy trong transaction của OrderService

    void onOrderPlaced(Order order);

    void onOrderDelivered(Order order);

    void onOrderCancelled(Order order);

    void onOrderReturned(Order order);
}
