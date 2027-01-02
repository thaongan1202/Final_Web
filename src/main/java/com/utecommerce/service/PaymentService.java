package com.utecommerce.service;

import com.utecommerce.dto.payment.PaymentResult;
import com.utecommerce.entity.Order;
import com.utecommerce.entity.PaymentMethod;

import java.util.List;
import java.util.Map;
import java.util.Optional;

public interface PaymentService {

    /** COD luôn dùng được; VNPAY chỉ khi đã cấu hình khóa sandbox. */
    boolean isAvailable(PaymentMethod method);

    /** Tạo giao dịch mới cho cả nhóm đơn và trả về URL cổng thanh toán. */
    String startOnlinePayment(Long userId, String orderGroupCode, String clientIp);

    /** Các phương thức khác mà khách đổi sang được khi đơn online chưa trả tiền; rỗng nếu đơn không đổi được. */
    List<PaymentMethod> getSwitchableMethods(Order order);

    /** Đổi phương thức cho mọi đơn chưa trả tiền trong nhóm, ví dụ khi cổng online bị lỗi. */
    void switchPaymentMethod(Long userId, String orderGroupCode, PaymentMethod target);

    /** Đơn đang chờ thanh toán online của khách trong nhóm, để trang kết quả gợi ý đổi phương thức. */
    Optional<Order> findUnpaidOrder(Long userId, String orderGroupCode);

    /** Dùng chung cho IPN và Return URL; gọi lặp lại nhiều lần vẫn chỉ ghi nhận một lần. */
    PaymentResult handleCallback(PaymentMethod method, Map<String, String> params);

    // Các bước gắn với vòng đời đơn hàng, chạy trong transaction của OrderService

    void onOrderPlaced(Order order);

    void onOrderDelivered(Order order);

    void onOrderCancelled(Order order);

    void onOrderReturned(Order order);
}
