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

    /** Khách tự hủy, chỉ khi đơn còn chờ xác nhận. */
    void cancelOrder(Long orderId, Long userId, String reason);

    /** Hoàn tất trả hàng sau khi M4 duyệt: đơn thành RETURNED và hoàn tồn kho. Gọi lại lần hai không có tác dụng. */
    void completeReturn(Long orderId, Long actorUserId);

    /** Hệ thống hủy đơn online quá hạn thanh toán. Không làm gì nếu đơn vừa được trả tiền. */
    void cancelIfStillUnpaid(Long orderId);
}
