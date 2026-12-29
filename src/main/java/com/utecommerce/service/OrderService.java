package com.utecommerce.service;

import com.utecommerce.dto.order.CheckoutRequest;
import com.utecommerce.dto.order.OrderTab;
import com.utecommerce.entity.Order;
import com.utecommerce.entity.OrderStatus;
import com.utecommerce.entity.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;

public interface OrderService {

    /** Đặt toàn bộ giỏ hàng; mỗi Shop thành một đơn, các đơn chung orderGroupCode. */
    List<Order> placeOrder(Long userId, CheckoutRequest request);

    Order getOrderByCode(String orderCode);

    /** 404 nếu đơn không tồn tại hoặc không thuộc về user. */
    Order getMyOrder(Long userId, String orderCode);

    List<Order> getOrdersByUserId(Long userId);

    Page<Order> getMyOrders(Long userId, OrderTab tab, Pageable pageable);

    Page<Order> getAllOrders(OrderStatus status, Pageable pageable);

    Page<Order> searchOrders(OrderStatus status, String keyword, Pageable pageable);

    Order getOrderById(Long orderId);

    /**
     * Đổi trạng thái đơn. Dùng chung cho Admin/Manager (mọi đơn), Vendor (đơn của shop mình,
     * từ xác nhận đến sẵn sàng giao hoặc hủy) và Shipper (đơn được gán, từ lấy hàng đến giao xong).
     */
    Order updateOrderStatus(Long orderId, OrderStatus newStatus, Long actorUserId, String note);

    /** Các trạng thái kế tiếp mà actor được phép chuyển, để vẽ nút trên giao diện. */
    List<OrderStatus> getAllowedTransitions(Order order, User actor);

    /** Admin/Manager hoặc chủ Shop gán shipper trước khi hàng được lấy. */
    void assignShipper(Long orderId, Long shipperId, Long actorUserId);

    List<User> getActiveShippers();

    /** Khách tự hủy trực tiếp khi đơn còn chờ xác nhận. */
    void cancelOrder(Long orderId, Long userId, String reason);

    /**
     * Nghiệp vụ hủy đơn chuẩn Shopee theo chặng:
     * - PENDING_CONFIRMATION: hủy ngay lập tức.
     * - CONFIRMED (đơn thường, không hỏa tốc, chưa bàn giao ĐVVC, không voucher đặc thù): hủy nhanh tự động.
     * - CONFIRMED (hỏa tốc / dùng voucher) hoặc PROCESSING / READY_FOR_PICKUP / PICKED_UP / SHIPPED:
     *   gửi tối đa 1 lần yêu cầu hủy chờ Shop/Admin xét duyệt trong 48h.
     */
    CancelOutcome requestOrderCancel(Long orderId, Long userId, String reason);

    /** Shop / Admin / Shipper (nếu đang giao) duyệt chấp nhận hoặc từ chối yêu cầu hủy đơn của khách. */
    Order resolveCancelRequest(Long orderId, Long actorUserId, boolean approve, String responseNote);

    /** Hệ thống tự động duyệt yêu cầu hủy nếu Shop/Sàn không phản hồi quá 48 giờ và đơn chưa giao xong. */
    void autoApproveOverdueCancelRequest(Long orderId);

    enum CancelOutcome {
        CANCELLED_IMMEDIATELY,
        REQUEST_SUBMITTED
    }

    /** Chuyển trạng thái đơn sang RETURN_REQUESTED khi khách gửi yêu cầu đổi trả (gọi qua hợp đồng M3-M4). */
    void markReturnRequested(Long orderId, Long userId);

    /** Hoàn trạng thái đơn từ RETURN_REQUESTED về DELIVERED khi yêu cầu đổi trả bị từ chối. */
    void revertReturnRequested(Long orderId, Long actorUserId, String reason);

    /** Hoàn tất trả hàng sau khi M4 duyệt: đơn thành RETURNED và hoàn tồn kho. Gọi lại lần hai không có tác dụng. */
    void completeReturn(Long orderId, Long actorUserId);

    /** Khách hàng tự xác nhận đã nhận được hàng khi đơn đang giao (SHIPPED -> DELIVERED). */
    Order confirmDeliveryByCustomer(Long orderId, Long userId);

    /** Khách hàng sửa thông tin người nhận & địa chỉ giao hàng tối đa 1 lần khi đơn còn chờ xác nhận. */
    Order updateShippingAddress(Long orderId, Long userId, String recipientName, String recipientPhone, String shippingAddress);

    /** Đưa các sản phẩm còn hàng của đơn cũ vào lại giỏ hàng trong 1 lần bấm. */
    ReorderResult reorderToCart(Long orderId, Long userId);

    record ReorderResult(int addedCount, int skippedCount) {
    }

    /** Hệ thống hủy đơn online quá hạn thanh toán. Không làm gì nếu đơn vừa được trả tiền. */
    void cancelIfStillUnpaid(Long orderId);
}
